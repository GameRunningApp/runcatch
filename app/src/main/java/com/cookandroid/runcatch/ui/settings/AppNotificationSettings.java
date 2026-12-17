package com.cookandroid.runcatch.ui.settings;

import android.content.Context;
import android.content.SharedPreferences;

public final class AppNotificationSettings {

    private static final String PREF_NAME = "runcatch_notification_settings";
    private static final String KEY_ALL_ENABLED = "all_notifications_enabled";
    private static final String KEY_REMINDER_VIBRATION_ENABLED =
            "reminder_vibration_enabled";

    private AppNotificationSettings() {
    }

    // 전체 알림 설정 조회
    public static boolean isAllEnabled(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );

        // 최초 실행 시 기본값은 ON
        return preferences.getBoolean(KEY_ALL_ENABLED, true);
    }

    // 전체 알림 설정 저장
    public static void setAllEnabled(Context context, boolean enabled) {
        SharedPreferences preferences = context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );

        preferences.edit()
                .putBoolean(KEY_ALL_ENABLED, enabled)
                .apply();
    }

    // 정기 러닝 알림 진동 설정 조회
    public static boolean isReminderVibrationEnabled(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );

        // 최초 실행 시 기본값은 ON
        return preferences.getBoolean(KEY_REMINDER_VIBRATION_ENABLED, true);
    }

    // 정기 러닝 알림 진동 설정 저장
    public static void setReminderVibrationEnabled(
            Context context,
            boolean enabled
    ) {
        SharedPreferences preferences = context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );

        preferences.edit()
                .putBoolean(KEY_REMINDER_VIBRATION_ENABLED, enabled)
                .apply();
    }
}
