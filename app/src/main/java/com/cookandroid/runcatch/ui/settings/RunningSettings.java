package com.cookandroid.runcatch.ui.settings;

import android.content.Context;
import android.content.SharedPreferences;

public final class RunningSettings {

    private static final String PREF_NAME = "runcatch_running_settings";

    private static final String KEY_VIBRATION_ENABLED = "vibration_enabled";
    private static final String KEY_VIBRATION_INTERVAL = "vibration_interval";

    private static final String KEY_REMINDER_ENABLED = "reminder_enabled";
    private static final String KEY_REMINDER_DAYS = "reminder_days";
    private static final String KEY_REMINDER_HOUR = "reminder_hour";
    private static final String KEY_REMINDER_MINUTE = "reminder_minute";

    // 요일 비트 값
    public static final int MONDAY = 1;
    public static final int TUESDAY = 2;
    public static final int WEDNESDAY = 4;
    public static final int THURSDAY = 8;
    public static final int FRIDAY = 16;
    public static final int SATURDAY = 32;
    public static final int SUNDAY = 64;

    private RunningSettings() {
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );
    }

    // 거리 도달 진동 사용 여부
    public static boolean isVibrationEnabled(Context context) {
        return getPreferences(context).getBoolean(
                KEY_VIBRATION_ENABLED, true
        );
    }

    public static void setVibrationEnabled(Context context, boolean enabled) {
        getPreferences(context).edit()
                .putBoolean(KEY_VIBRATION_ENABLED, enabled)
                .apply();
    }

    // 진동 간격 (미터)
    public static int getVibrationInterval(Context context) {
        return getPreferences(context).getInt(
                KEY_VIBRATION_INTERVAL, 1000
        );
    }

    public static void setVibrationInterval(Context context, int interval) {
        getPreferences(context).edit()
                .putInt(KEY_VIBRATION_INTERVAL, interval)
                .apply();
    }

    // 정기 러닝 알림 사용 여부
    public static boolean isReminderEnabled(Context context) {
        return getPreferences(context).getBoolean(
                KEY_REMINDER_ENABLED, false
        );
    }

    public static void setReminderEnabled(Context context, boolean enabled) {
        getPreferences(context).edit()
                .putBoolean(KEY_REMINDER_ENABLED, enabled)
                .apply();
    }

    // 알림 요일
    public static int getReminderDays(Context context) {
        return getPreferences(context).getInt(
                KEY_REMINDER_DAYS, MONDAY | WEDNESDAY | FRIDAY
        );
    }

    public static void setReminderDays(Context context, int days) {
        getPreferences(context).edit()
                .putInt(KEY_REMINDER_DAYS, days)
                .apply();
    }

    // 알림 시간
    public static int getReminderHour(Context context) {
        return getPreferences(context).getInt(
                KEY_REMINDER_HOUR, 19
        );
    }

    public static int getReminderMinute(Context context) {
        return getPreferences(context).getInt(
                KEY_REMINDER_MINUTE, 0
        );
    }

    public static void setReminderTime(Context context, int hour, int minute) {
        getPreferences(context).edit()
                .putInt(KEY_REMINDER_HOUR, hour)
                .putInt(KEY_REMINDER_MINUTE, minute)
                .apply();
    }
}
