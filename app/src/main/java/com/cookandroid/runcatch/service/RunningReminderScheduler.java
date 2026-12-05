package com.cookandroid.runcatch.service;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.cookandroid.runcatch.ui.settings.RunningSettings;

import java.util.Calendar;

public final class RunningReminderScheduler {

    private static final int REQUEST_CODE = 2001;

    private RunningReminderScheduler() {
    }

    // 다음 정기 러닝 알림 예약
    public static void scheduleNext(Context context) {

        // 알림이 꺼져 있거나 선택한 요일이 없으면 예약 취소
        if (!RunningSettings.isReminderEnabled(context)
                || RunningSettings.getReminderDays(context) == 0) {
            cancel(context);
            return;
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        if (alarmManager == null) return;

        int selectedDays = RunningSettings.getReminderDays(context);
        int hour = RunningSettings.getReminderHour(context);
        int minute = RunningSettings.getReminderMinute(context);

        Calendar now = Calendar.getInstance();
        Calendar nextAlarm = Calendar.getInstance();

        boolean found = false;

        // 오늘부터 7일 이내에서 다음 알림 날짜 찾기
        for (int i = 0; i <= 7; i++) {

            nextAlarm.setTimeInMillis(now.getTimeInMillis());
            nextAlarm.add(Calendar.DAY_OF_YEAR, i);

            nextAlarm.set(Calendar.HOUR_OF_DAY, hour);
            nextAlarm.set(Calendar.MINUTE, minute);
            nextAlarm.set(Calendar.SECOND, 0);
            nextAlarm.set(Calendar.MILLISECOND, 0);

            int dayValue = getDayValue(nextAlarm.get(Calendar.DAY_OF_WEEK));

            if ((selectedDays & dayValue) != 0
                    && nextAlarm.after(now)) {
                found = true;
                break;
            }
        }

        if (!found) {
            cancel(context);
            return;
        }

        Intent intent = new Intent(context, RunningReminderReceiver.class);
        intent.setAction("com.cookandroid.runcatch.RUNNING_REMINDER");

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        long triggerTime = nextAlarm.getTimeInMillis();

        // 정확한 알람 권한이 있으면 정확하게 예약
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && alarmManager.canScheduleExactAlarms()) {

            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
            );

        } else {

            // 정확한 알람 권한이 없으면 지연될 수 있는 알람으로 예약
            alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
            );
        }
    }

    // 기존 예약 취소
    public static void cancel(Context context) {

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);

        Intent intent = new Intent(context, RunningReminderReceiver.class);
        intent.setAction("com.cookandroid.runcatch.RUNNING_REMINDER");

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }

        pendingIntent.cancel();
    }

    // RunningSettings의 요일 값과 Calendar 요일 값 연결
    private static int getDayValue(int calendarDay) {

        switch (calendarDay) {
            case Calendar.MONDAY:
                return RunningSettings.MONDAY;

            case Calendar.TUESDAY:
                return RunningSettings.TUESDAY;

            case Calendar.WEDNESDAY:
                return RunningSettings.WEDNESDAY;

            case Calendar.THURSDAY:
                return RunningSettings.THURSDAY;

            case Calendar.FRIDAY:
                return RunningSettings.FRIDAY;

            case Calendar.SATURDAY:
                return RunningSettings.SATURDAY;

            case Calendar.SUNDAY:
                return RunningSettings.SUNDAY;

            default:
                return 0;
        }
    }
}
