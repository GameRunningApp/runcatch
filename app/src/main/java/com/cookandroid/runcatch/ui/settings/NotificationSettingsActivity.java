package com.cookandroid.runcatch.ui.settings;

import android.Manifest;
import android.app.NotificationManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.ui.common.BaseActivity;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class NotificationSettingsActivity extends BaseActivity {

    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentViewEdgeToEdge(
                R.layout.activity_notification_settings,
                R.id.notificationSettings
        );

        // Android 알림 권한 요청 준비
        notificationPermissionLauncher =
                registerForActivityResult(
                        new ActivityResultContracts.RequestPermission(),
                        isGranted -> {
                            if (isGranted) {
                                Toast.makeText(
                                        this,
                                        "알림 권한이 허용되었습니다.",
                                        Toast.LENGTH_SHORT
                                ).show();
                            } else {
                                Toast.makeText(
                                        this,
                                        "시스템 설정에서 알림 권한을 허용해야 알림을 받을 수 있습니다.",
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                );

        // 뒤로 가기
        TextView backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // 전체 알림 스위치
        SwitchMaterial allNotificationSwitch =
                findViewById(R.id.allNotificationSwitch);

        // 저장된 전체 알림 설정 불러오기
        allNotificationSwitch.setChecked(
                AppNotificationSettings.isAllEnabled(this)
        );

        // 전체 알림 설정 변경 시 저장
        allNotificationSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {

                    AppNotificationSettings.setAllEnabled(
                            this,
                            isChecked
                    );

                    if (isChecked) {
                        // 전체 알림 ON: Android 알림 권한 확인
                        checkNotificationPermission();
                    } else {
                        // 전체 알림 OFF: 이미 표시된 정기 러닝 알림 취소
                        cancelRunningReminderNotification();
                    }
                }
        );

        // 정기 러닝 알림 진동 스위치
        SwitchMaterial reminderVibrationSwitch =
                findViewById(R.id.reminderVibrationSwitch);

        // 저장된 진동 설정 불러오기
        reminderVibrationSwitch.setChecked(
                AppNotificationSettings.isReminderVibrationEnabled(this)
        );

        // 진동 설정 변경 시 저장
        reminderVibrationSwitch.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {
                    AppNotificationSettings.setReminderVibrationEnabled(
                            this,
                            isChecked
                    );
                }
        );
    }

    // Android 알림 권한 확인 및 요청
    private void checkNotificationPermission() {

        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED) {

            notificationPermissionLauncher.launch(
                    Manifest.permission.POST_NOTIFICATIONS
            );
        }
    }

    // 이미 표시된 정기 러닝 알림 취소
    private void cancelRunningReminderNotification() {

        NotificationManager manager =
                (NotificationManager) getSystemService(
                        NOTIFICATION_SERVICE
                );

        if (manager != null) {
            manager.cancel(2002);
        }
    }
}
