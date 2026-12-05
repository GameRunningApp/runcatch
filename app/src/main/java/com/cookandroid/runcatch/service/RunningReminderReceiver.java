package com.cookandroid.runcatch.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.core.Session;
import com.cookandroid.runcatch.ui.auth.LoginActivity;
import com.cookandroid.runcatch.ui.home.MainActivity;
import com.cookandroid.runcatch.ui.settings.AppNotificationSettings;
import com.cookandroid.runcatch.ui.settings.RunningSettings;

public class RunningReminderReceiver extends BroadcastReceiver {

    // 진동 ON/OFF에 따라 사용할 알림 채널
    private static final String CHANNEL_ID_VIBRATION =
            "running_reminder_vibration";
    private static final String CHANNEL_ID_SILENT =
            "running_reminder_silent";

    private static final int NOTIFICATION_ID = 2002;

    // 진동 패턴
    private static final long[] VIBRATION_PATTERN = {
            0, 300, 200, 300
    };

    @Override
    public void onReceive(Context context, Intent intent) {

        // 정기 러닝 알림 설정이 꺼져 있으면 종료
        if (!RunningSettings.isReminderEnabled(context)
                || RunningSettings.getReminderDays(context) == 0) {
            RunningReminderScheduler.cancel(context);
            return;
        }

        // 전체 알림 설정 및 Android 알림 권한 확인
        if (AppNotificationSettings.isAllEnabled(context)
                && canShowNotification(context)) {
            showNotification(context);
        }

        // 다음 정기 알림 예약
        RunningReminderScheduler.scheduleNext(context);
    }

    // Android 알림 권한 확인
    private boolean canShowNotification(Context context) {

        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }

        NotificationManager manager =
                (NotificationManager) context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        return manager != null && manager.areNotificationsEnabled();
    }

    // 정기 러닝 알림 표시
    private void showNotification(Context context) {

        NotificationManager manager =
                (NotificationManager) context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        if (manager == null) return;

        // 저장된 정기 러닝 알림 진동 설정 확인
        boolean vibrationEnabled =
                AppNotificationSettings.isReminderVibrationEnabled(context);

        // 진동 설정에 따라 채널 ID 결정
        String channelId = vibrationEnabled
                ? CHANNEL_ID_VIBRATION
                : CHANNEL_ID_SILENT;

        // Android 8.0 이상 알림 채널 생성
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel = new NotificationChannel(
                    channelId,
                    vibrationEnabled
                            ? "정기 러닝 알림 (진동)"
                            : "정기 러닝 알림 (무음)",
                    NotificationManager.IMPORTANCE_DEFAULT
            );

            channel.setDescription(
                    "설정한 요일과 시간에 러닝을 알려줍니다."
            );

            // 진동 ON/OFF 설정
            channel.enableVibration(vibrationEnabled);

            if (vibrationEnabled) {
                channel.setVibrationPattern(VIBRATION_PATTERN);
            }

            manager.createNotificationChannel(channel);
        }

        // 로그인 여부에 따라 이동할 화면 결정
        String userId = Session.userId(context);

        Intent targetIntent;

        if (userId != null && !userId.trim().isEmpty()) {
            targetIntent = new Intent(context, MainActivity.class);
        } else {
            targetIntent = new Intent(context, LoginActivity.class);
        }

        // 기존 화면 스택을 초기화하고 목적 화면으로 이동
        targetIntent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                targetIntent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, channelId)
                        .setSmallIcon(R.drawable.ic_launcher_foreground)
                        .setContentTitle("오늘은 러닝하기 좋은 날이에요!")
                        .setContentText("설정한 러닝 시간이 되었어요. 함께 달려볼까요?")
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .setContentIntent(contentIntent);

        // Android 8.0 미만에서는 알림 자체에 진동 설정
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (vibrationEnabled) {
                builder.setVibrate(VIBRATION_PATTERN);
            } else {
                builder.setVibrate(new long[]{0});
            }
        }

        manager.notify(NOTIFICATION_ID, builder.build());
    }
}
