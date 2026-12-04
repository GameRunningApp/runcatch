package com.cookandroid.runcatch.ui.record;

import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.core.Session;
import com.cookandroid.runcatch.core.domain.RunRecord;
import com.cookandroid.runcatch.core.domain.RunStreak;
import com.cookandroid.runcatch.core.local.RunCatchDbHelper;
import com.cookandroid.runcatch.ui.common.BaseActivity;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;



import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * [구조변경] 예전 위치: com.cookandroid.runcatch.RecordActivity (→ ui.record)
 *   주 시작 계산은 RunStreak.weekStartMillis()로 옮김 (시간 표시는 아직 이 화면의 formatDuration)
 */
public class RecordActivity extends BaseActivity {

    private static final String[] WEEK_DAYS = {"월", "화", "수", "목", "금", "토", "일"};
    private static final int COLLAPSED_COUNT = 3;
    private static final int MAX_BAR_HEIGHT_DP = 64;
    private static final int MIN_BAR_HEIGHT_DP = 4;

    private List<RunRecord> records;
    private final float[][] chartSeries = new float[RunChartView.Metric.values().length][];
    private TextView[] xAxisTabs;
    private TextView[] yAxisTabs;
    private RunChartView.Metric xMetric = RunChartView.Metric.DISTANCE;
    private RunChartView.Metric yMetric = RunChartView.Metric.PACE;
    private String chartRunLabel = "";
    private boolean expanded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentViewEdgeToEdgeWithHeader(R.layout.activity_record, R.id.record);
        setupBottomNav(R.id.recordNavButton);

        RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);
        String userId = Session.userId(this);

        bindWeeklySummary(db.getRunsSince(userId, RunStreak.weekStartMillis(System.currentTimeMillis(), TimeZone.getDefault())));
        setupRunChart();

        records = db.getRunsSince(userId, 0);
        bindRecords();

        TextView moreRecordsButton = findViewById(R.id.moreRecordsButton);
        moreRecordsButton.setOnClickListener(v -> {
            expanded = !expanded;
            bindRecords();
        });
    }
    private int dayIndex(Calendar cal) {
        // Calendar.DAY_OF_WEEK는 일요일 1 ~ 토요일 7
        return (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }
    private void bindWeeklySummary(List<RunRecord> weekRuns) {
        TextView weeklyDistanceText = findViewById(R.id.weeklyDistanceText);
        TextView weeklyTimeText = findViewById(R.id.weeklyTimeText);

        double[] dailyKm = new double[WEEK_DAYS.length];
        double totalSeconds = 0;
        Calendar cal = Calendar.getInstance();
        for (RunRecord run : weekRuns) {
            cal.setTimeInMillis(run.runDate);
            dailyKm[dayIndex(cal)] += run.distance / 1000.0;
            totalSeconds += run.duration;
        }

        double totalKm = 0;
        double maxKm = 0;
        for (double km : dailyKm) {
            totalKm += km;
            maxKm = Math.max(maxKm, km);
        }

        weeklyDistanceText.setText(String.format(Locale.US, "%.1f Km", totalKm));
        weeklyTimeText.setText(formatTotalTime(Math.round(totalSeconds)));

        bindWeekChart(dailyKm, maxKm);
    }

    private void bindWeekChart(double[] dailyKm, double maxKm) {
        LinearLayout weekChart = findViewById(R.id.weekChart);
        weekChart.removeAllViews();

        LayoutInflater inflater = LayoutInflater.from(this);
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < WEEK_DAYS.length; i++) {
            View column = inflater.inflate(R.layout.item_week_bar, weekChart, false);
            View weekBar = column.findViewById(R.id.weekBar);
            TextView weekDayText = column.findViewById(R.id.weekDayText);

            double km = i < dailyKm.length ? dailyKm[i] : 0;
            int heightDp = maxKm > 0 && km > 0
                    ? (int) Math.max(MIN_BAR_HEIGHT_DP, Math.round(km / maxKm * MAX_BAR_HEIGHT_DP))
                    : MIN_BAR_HEIGHT_DP;

            ViewGroup.LayoutParams params = weekBar.getLayoutParams();
            params.height = Math.round(heightDp * density);
            weekBar.setLayoutParams(params);
            weekBar.setBackgroundResource(km > 0 ? R.drawable.bg_week_bar : R.drawable.bg_week_bar_empty);

            weekDayText.setText(WEEK_DAYS[i]);
            weekChart.addView(column);
        }
    }

    private void setupRunChart() {
        RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);
        List<RunRecord> latestRuns = db.getRecentRuns(Session.userId(this), 1);
        RunPaceSeries series = RunPaceSeries.empty();
        if (!latestRuns.isEmpty()) {
            RunRecord latest = latestRuns.get(0);
            series = RunPaceSeries.from(db.getGpsPoints(latest.runningNumber));
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(latest.runDate);
            chartRunLabel = (cal.get(Calendar.MONTH) + 1) + "/" + cal.get(Calendar.DAY_OF_MONTH) + " 러닝 · ";
        }
        buildChartSeries(series.distanceKm, series.paceSeconds);

        xAxisTabs = new TextView[]{
                findViewById(R.id.xDistanceTab),
                findViewById(R.id.xTimeTab),
                findViewById(R.id.xPaceTab),
                findViewById(R.id.xSpeedTab)
        };
        yAxisTabs = new TextView[]{
                findViewById(R.id.yDistanceTab),
                findViewById(R.id.yTimeTab),
                findViewById(R.id.yPaceTab),
                findViewById(R.id.ySpeedTab)
        };

        RunChartView.Metric[] metrics = RunChartView.Metric.values();
        for (int i = 0; i < metrics.length; i++) {
            RunChartView.Metric metric = metrics[i];
            xAxisTabs[i].setOnClickListener(v ->
                    selectAxes(metric, metric == yMetric ? xMetric : yMetric));
            yAxisTabs[i].setOnClickListener(v ->
                    selectAxes(metric == xMetric ? yMetric : xMetric, metric));
        }

        selectAxes(xMetric, yMetric);
    }

    private void buildChartSeries(float[] distances, float[] paceSeconds) {
        int count = Math.min(distances.length, paceSeconds.length);
        float[] distanceKm = new float[count];
        float[] minutes = new float[count];
        float[] paces = new float[count];
        float[] speeds = new float[count];

        float elapsedSeconds = 0;
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                elapsedSeconds += (distances[i] - distances[i - 1]) * paceSeconds[i];
            }
            distanceKm[i] = distances[i];
            minutes[i] = elapsedSeconds / 60f;
            paces[i] = paceSeconds[i];
            speeds[i] = paceSeconds[i] > 0 ? 3600f / paceSeconds[i] : 0;
        }

        chartSeries[RunChartView.Metric.DISTANCE.ordinal()] = distanceKm;
        chartSeries[RunChartView.Metric.TIME.ordinal()] = minutes;
        chartSeries[RunChartView.Metric.PACE.ordinal()] = paces;
        chartSeries[RunChartView.Metric.SPEED.ordinal()] = speeds;
    }

    private void selectAxes(RunChartView.Metric x, RunChartView.Metric y) {
        xMetric = x;
        yMetric = y;

        for (int i = 0; i < xAxisTabs.length; i++) {
            xAxisTabs[i].setSelected(i == x.ordinal());
            yAxisTabs[i].setSelected(i == y.ordinal());
        }

        RunChartView runChart = findViewById(R.id.runChart);
        TextView chartSummaryText = findViewById(R.id.chartSummaryText);
        TextView chartDescriptionText = findViewById(R.id.chartDescriptionText);

        runChart.setData(chartSeries[x.ordinal()], chartSeries[y.ordinal()], x, y);
        chartSummaryText.setText(chartSummary(y));

        if (chartSeries[RunChartView.Metric.DISTANCE.ordinal()].length < 2) {
            chartDescriptionText.setText("러닝을 기록하면 구간별 변화를 볼 수 있어요");
            return;
        }

        String description = chartRunLabel + x.label + "에 따른 " + y.label + " 변화";
        if (y == RunChartView.Metric.PACE) {
            description += " · 위로 갈수록 빨라요";
        }
        chartDescriptionText.setText(description);
    }

    private String chartSummary(RunChartView.Metric metric) {
        float[] distances = chartSeries[RunChartView.Metric.DISTANCE.ordinal()];
        float[] minutes = chartSeries[RunChartView.Metric.TIME.ordinal()];
        if (distances.length == 0) {
            return "";
        }

        float totalKm = distances[distances.length - 1] - distances[0];
        float totalSeconds = minutes[minutes.length - 1] * 60f;
        float averagePace = totalKm > 0 ? totalSeconds / totalKm : 0;

        switch (metric) {
            case PACE:
                int pace = Math.round(averagePace);
                return String.format(Locale.US, "평균 %d'%02d\"/km", pace / 60, pace % 60);
            case SPEED:
                return String.format(Locale.US, "평균 %.1f km/h",
                        averagePace > 0 ? 3600f / averagePace : 0);
            case TIME:
                return "총 " + formatDuration(Math.round(totalSeconds));
            default:
                return String.format(Locale.US, "총 %.1f Km", totalKm);
        }
    }

    private void bindRecords() {
        LinearLayout recordListContainer = findViewById(R.id.recordListContainer);
        TextView emptyRecordText = findViewById(R.id.emptyRecordText);
        TextView moreRecordsButton = findViewById(R.id.moreRecordsButton);

        recordListContainer.removeAllViews();

        if (records.isEmpty()) {
            emptyRecordText.setVisibility(View.VISIBLE);
            moreRecordsButton.setVisibility(View.GONE);
            return;
        }

        emptyRecordText.setVisibility(View.GONE);

        int count = expanded ? records.size() : Math.min(COLLAPSED_COUNT, records.size());
        LayoutInflater inflater = LayoutInflater.from(this);
        Calendar cal = Calendar.getInstance();

        for (int i = 0; i < count; i++) {
            RunRecord record = records.get(i);
            View item = inflater.inflate(R.layout.item_record, recordListContainer, false);

            TextView recordDateText = item.findViewById(R.id.recordDateText);
            TextView recordDistanceText = item.findViewById(R.id.recordDistanceText);
            TextView recordTimeText = item.findViewById(R.id.recordTimeText);

            cal.setTimeInMillis(record.runDate);
            recordDateText.setText((cal.get(Calendar.MONTH) + 1) + "월 "
                    + cal.get(Calendar.DAY_OF_MONTH) + "일");
            // DB 단위: distance m, duration 초
            recordDistanceText.setText(String.format(Locale.US, "%.1f Km", record.distance / 1000.0));
            recordTimeText.setText(formatDuration(Math.round(record.duration)));

            recordListContainer.addView(item);
        }

        if (records.size() > COLLAPSED_COUNT) {
            moreRecordsButton.setVisibility(View.VISIBLE);
            moreRecordsButton.setText(expanded ? "접기" : "더보기");
        } else {
            moreRecordsButton.setVisibility(View.GONE);
        }
    }

    private String formatDuration(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (hours > 0) {
            return hours + "시간 " + minutes + "분 " + secs + "초";
        }
        return minutes + "분 " + secs + "초";
    }

    private String formatTotalTime(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        if (hours > 0) {
            return hours + "시간 " + minutes + "분";
        }
        return minutes + "분";
    }
}
