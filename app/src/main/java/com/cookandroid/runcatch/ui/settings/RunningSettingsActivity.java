package com.cookandroid.runcatch.ui.settings;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.service.RunningReminderScheduler;
import com.cookandroid.runcatch.ui.common.BaseActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.Locale;

public class RunningSettingsActivity extends BaseActivity {

    private SwitchMaterial vibrationSwitch;
    private SwitchMaterial reminderSwitch;

    private RadioGroup vibrationIntervalGroup;
    private TextView reminderTimeText;

    private final int[] dayButtonIds = {
            R.id.dayMonday,
            R.id.dayTuesday,
            R.id.dayWednesday,
            R.id.dayThursday,
            R.id.dayFriday,
            R.id.daySaturday,
            R.id.daySunday
    };

    private final int[] dayValues = {
            RunningSettings.MONDAY,
            RunningSettings.TUESDAY,
            RunningSettings.WEDNESDAY,
            RunningSettings.THURSDAY,
            RunningSettings.FRIDAY,
            RunningSettings.SATURDAY,
            RunningSettings.SUNDAY
    };

    private int selectedDays;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentViewEdgeToEdge(
                R.layout.activity_running_settings,
                R.id.runningSettings
        );

        // 화면 요소 연결
        TextView backButton = findViewById(R.id.backButton);
        vibrationSwitch = findViewById(R.id.vibrationSwitch);
        reminderSwitch = findViewById(R.id.reminderSwitch);
        vibrationIntervalGroup = findViewById(R.id.vibrationIntervalGroup);
        reminderTimeText = findViewById(R.id.reminderTimeText);

        // 뒤로 가기
        backButton.setOnClickListener(v -> finish());

        // 저장된 설정 불러오기
        loadSettings();

        // 거리 도달 진동 ON/OFF
        vibrationSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            RunningSettings.setVibrationEnabled(this, isChecked);
            updateVibrationControls();
        });

        // 진동 간격 변경
        vibrationIntervalGroup.setOnCheckedChangeListener((group, checkedId) -> {
            int interval = 1000;

            if (checkedId == R.id.interval500) {
                interval = 500;
            } else if (checkedId == R.id.interval2000) {
                interval = 2000;
            } else if (checkedId == R.id.interval5000) {
                interval = 5000;
            }

            RunningSettings.setVibrationInterval(this, interval);
        });

        // 정기 러닝 알림 ON/OFF
        reminderSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            RunningSettings.setReminderEnabled(this, isChecked);
            updateReminderControls();

            // 알림 예약 또는 취소
            if (isChecked) {
                RunningReminderScheduler.scheduleNext(this);
            } else {
                RunningReminderScheduler.cancel(this);
            }
        });

        // 요일 버튼
        for (int i = 0; i < dayButtonIds.length; i++) {
            final int index = i;

            MaterialButton dayButton = findViewById(dayButtonIds[i]);

            dayButton.setOnClickListener(v -> {
                int dayValue = dayValues[index];

                if ((selectedDays & dayValue) != 0) {
                    selectedDays &= ~dayValue;
                } else {
                    selectedDays |= dayValue;
                }

                RunningSettings.setReminderDays(this, selectedDays);
                updateDayButtons();

                // 요일 변경에 맞춰 알림 예약 갱신
                if (reminderSwitch.isChecked()) {
                    RunningReminderScheduler.scheduleNext(this);
                }
            });
        }

        // 알림 시간 선택
        reminderTimeText.setOnClickListener(v -> showTimePicker());
    }

    // 저장된 설정 불러오기
    private void loadSettings() {

        vibrationSwitch.setChecked(
                RunningSettings.isVibrationEnabled(this)
        );

        int interval = RunningSettings.getVibrationInterval(this);

        if (interval == 500) {
            vibrationIntervalGroup.check(R.id.interval500);
        } else if (interval == 2000) {
            vibrationIntervalGroup.check(R.id.interval2000);
        } else if (interval == 5000) {
            vibrationIntervalGroup.check(R.id.interval5000);
        } else {
            vibrationIntervalGroup.check(R.id.interval1000);
        }

        reminderSwitch.setChecked(
                RunningSettings.isReminderEnabled(this)
        );

        selectedDays = RunningSettings.getReminderDays(this);

        updateDayButtons();
        updateReminderTimeText();
        updateVibrationControls();
        updateReminderControls();

        // 저장된 설정에 따라 알림 예약 복원
        if (RunningSettings.isReminderEnabled(this)) {
            RunningReminderScheduler.scheduleNext(this);
        } else {
            RunningReminderScheduler.cancel(this);
        }
    }

    // 진동 설정 활성화 상태
    private void updateVibrationControls() {
        vibrationIntervalGroup.setEnabled(vibrationSwitch.isChecked());

        for (int i = 0; i < vibrationIntervalGroup.getChildCount(); i++) {
            vibrationIntervalGroup.getChildAt(i)
                    .setEnabled(vibrationSwitch.isChecked());
        }
    }

    // 정기 알림 설정 활성화 상태
    private void updateReminderControls() {
        boolean enabled = reminderSwitch.isChecked();

        for (int id : dayButtonIds) {
            MaterialButton button = findViewById(id);
            button.setEnabled(enabled);
        }

        reminderTimeText.setEnabled(enabled);
    }

    // 요일 버튼 선택 상태 표시
    private void updateDayButtons() {
        for (int i = 0; i < dayButtonIds.length; i++) {
            MaterialButton button = findViewById(dayButtonIds[i]);

            boolean selected = (selectedDays & dayValues[i]) != 0;

            button.setStrokeColorResource(
                    selected ? R.color.primary : R.color.card_stroke
            );

            button.setTextColor(
                    getColor(selected ? R.color.primary : R.color.text_primary)
            );
        }
    }

    // 시간 선택 창
    private void showTimePicker() {
        int hour = RunningSettings.getReminderHour(this);
        int minute = RunningSettings.getReminderMinute(this);

        TimePickerDialog dialog = new TimePickerDialog(
                this,
                (view, selectedHour, selectedMinute) -> {
                    RunningSettings.setReminderTime(
                            this,
                            selectedHour,
                            selectedMinute
                    );

                    updateReminderTimeText();

                    // 시간 변경에 맞춰 알림 예약 갱신
                    if (reminderSwitch.isChecked()) {
                        RunningReminderScheduler.scheduleNext(this);
                    }
                },
                hour,
                minute,
                false
        );

        dialog.show();
    }

    // 저장된 알림 시간 표시
    private void updateReminderTimeText() {
        int hour = RunningSettings.getReminderHour(this);
        int minute = RunningSettings.getReminderMinute(this);

        String period = hour < 12 ? "오전" : "오후";
        int displayHour = hour % 12;

        if (displayHour == 0) {
            displayHour = 12;
        }

        reminderTimeText.setText(
                String.format(
                        Locale.KOREA,
                        "알림 시간       %s %d:%02d",
                        period,
                        displayHour,
                        minute
                )
        );
    }
}
