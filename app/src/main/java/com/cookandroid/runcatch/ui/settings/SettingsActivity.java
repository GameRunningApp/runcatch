package com.cookandroid.runcatch.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.core.Session;
import com.cookandroid.runcatch.core.local.RunCatchDbHelper;
import com.cookandroid.runcatch.remote.RunCatchApi;
import com.cookandroid.runcatch.remote.ServerPassword;
import com.cookandroid.runcatch.ui.auth.LoginActivity;
import com.cookandroid.runcatch.ui.auth.SocialLogin;
import com.cookandroid.runcatch.ui.common.BaseActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends BaseActivity {

    // 서버 통신용 작업 스레드
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();

    // 비밀번호 해시 및 로컬 DB 작업용 스레드
    private final ExecutorService accountExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 설정 화면 출력
        setContentViewEdgeToEdge(R.layout.activity_settings, R.id.settings);

        // 뒤로 가기 버튼
        TextView backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // 로그아웃 버튼
        TextView logoutButton = findViewById(R.id.logoutButton);
        logoutButton.setOnClickListener(v -> showLogoutDialog());

        // 닉네임 변경 버튼
        TextView nicknameChangeButton = findViewById(R.id.nicknameChangeButton);
        nicknameChangeButton.setOnClickListener(v -> showNicknameChangeDialog());

        // 비밀번호 변경 버튼
        TextView changePasswordButton = findViewById(R.id.changePasswordButton);
        changePasswordButton.setOnClickListener(v -> showChangePasswordDialog());

        // 회원 탈퇴 버튼
        TextView deleteAccountButton = findViewById(R.id.deleteAccountButton);
        deleteAccountButton.setOnClickListener(v -> showDeleteAccountDialog());

        // 앱 정보 버튼
        TextView appInfoButton = findViewById(R.id.appInfoButton);
        appInfoButton.setOnClickListener(v -> {
            Intent intent = new Intent(SettingsActivity.this, AppInfoActivity.class);
            startActivity(intent);
        });

        // 러닝 설정 버튼
        TextView runningSettingsButton = findViewById(R.id.runningSettingsButton);
        runningSettingsButton.setOnClickListener(v -> {
            Intent intent = new Intent(SettingsActivity.this, RunningSettingsActivity.class);
            startActivity(intent);
        });

        // 알림 설정 버튼
        TextView notificationSettingsButton = findViewById(R.id.notificationSettingsButton);
        notificationSettingsButton.setOnClickListener(v -> {
            Intent intent = new Intent(SettingsActivity.this, NotificationSettingsActivity.class);
            startActivity(intent);
        });
    }

    // 닉네임 변경 입력 창
    private void showNicknameChangeDialog() {
        String userId = Session.userId(this);

        if (userId == null || userId.isEmpty()) {
            Toast.makeText(this, "로그인 정보를 확인할 수 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }

        RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);

        // 현재 닉네임 조회
        String currentNickname = db.findNicknameByUserId(userId);

        if (currentNickname == null) {
            Toast.makeText(this, "사용자 정보를 찾을 수 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }

        // 새 닉네임 입력창
        EditText nicknameInput = new EditText(this);
        nicknameInput.setSingleLine(true);
        nicknameInput.setHint("새 닉네임 (2~10자)");
        nicknameInput.setText(currentNickname);
        nicknameInput.setSelection(nicknameInput.length());

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("닉네임 변경")
                .setMessage("현재 닉네임: " + currentNickname)
                .setView(nicknameInput)
                .setNegativeButton("취소", (d, which) -> d.dismiss())
                .setPositiveButton("변경", null)
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String newNickname = nicknameInput.getText().toString().trim();

                // 닉네임 글자 수 검사
                int nicknameLength = newNickname.codePointCount(0, newNickname.length());

                if (nicknameLength < 2 || nicknameLength > 10) {
                    Toast.makeText(this, "닉네임은 2~10자로 입력해주세요.", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (newNickname.equals(currentNickname)) {
                    Toast.makeText(this, "현재 닉네임과 같습니다.", Toast.LENGTH_SHORT).show();
                    return;
                }

                // 중복 요청 방지
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);

                networkExecutor.execute(() -> {

                    // 서버에 닉네임 변경 요청
                    try {
                        JSONObject body = new JSONObject();
                        body.put("nickname", newNickname);

                        RunCatchApi.put(
                                "/users/" + RunCatchApi.encode(userId) + "/nickname",
                                body
                        );

                    } catch (RunCatchApi.ApiException e) {
                        runOnUiThread(() -> {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);

                            if (e.code == 409 && "nickname_taken".equals(e.getMessage())) {
                                Toast.makeText(
                                        this,
                                        "이미 사용 중인 닉네임입니다.",
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else if (e.code == 404) {
                                Toast.makeText(
                                        this,
                                        "사용자 정보를 찾을 수 없습니다.",
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else {
                                Toast.makeText(
                                        this,
                                        "닉네임 변경에 실패했습니다.",
                                        Toast.LENGTH_SHORT
                                ).show();
                            }
                        });
                        return;

                    } catch (Exception e) {
                        android.util.Log.e("SettingsActivity", "닉네임 변경 서버 요청 실패", e);

                        runOnUiThread(() -> {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            Toast.makeText(
                                    this,
                                    "서버 연결에 실패했습니다. 잠시 후 다시 시도해주세요.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        });
                        return;
                    }

                    // 서버 변경 성공 후 로컬 SQLite 갱신
                    try {
                        boolean localUpdated = db.updateNickname(userId, newNickname);

                        runOnUiThread(() -> {
                            if (localUpdated) {
                                dialog.dismiss();
                                Toast.makeText(
                                        this,
                                        "닉네임이 변경되었습니다.",
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else {
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                Toast.makeText(
                                        this,
                                        "서버 닉네임은 변경됐지만 로컬 저장에 실패했습니다. 다시 확인해주세요.",
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        });

                    } catch (Exception e) {
                        android.util.Log.e("SettingsActivity", "로컬 닉네임 저장 실패", e);

                        runOnUiThread(() -> {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            Toast.makeText(
                                    this,
                                    "서버 닉네임은 변경됐지만 로컬 저장에 실패했습니다. 다시 확인해주세요.",
                                    Toast.LENGTH_LONG
                            ).show();
                        });
                    }
                });
            });
        });

        dialog.show();
    }

    // 비밀번호 변경 입력 창
    private void showEmailPasswordChangeDialog() {
        String userId = Session.userId(this);
        String provider = Session.provider(this);

        if (userId == null || userId.isEmpty()) {
            Toast.makeText(this, "로그인 정보를 확인할 수 없습니다.", Toast.LENGTH_SHORT).show();
            return;
        }

        // 소셜 로그인 계정은 로컬 비밀번호가 없으므로 변경 불가
        if (!Session.PROVIDER_EMAIL.equals(provider)) {
            Toast.makeText(
                    this,
                    "일반 이메일 계정만 비밀번호를 변경할 수 있습니다.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);

        // 비밀번호 입력 영역
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);

        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding / 2, padding, 0);

        // 현재 비밀번호 입력창
        EditText currentPasswordInput = new EditText(this);
        currentPasswordInput.setSingleLine(true);
        currentPasswordInput.setHint("현재 비밀번호");
        currentPasswordInput.setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        // 새 비밀번호 입력창
        EditText newPasswordInput = new EditText(this);
        newPasswordInput.setSingleLine(true);
        newPasswordInput.setHint("새 비밀번호");
        newPasswordInput.setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        // 새 비밀번호 확인 입력창
        EditText confirmPasswordInput = new EditText(this);
        confirmPasswordInput.setSingleLine(true);
        confirmPasswordInput.setHint("새 비밀번호 확인");
        confirmPasswordInput.setInputType(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        layout.addView(currentPasswordInput);
        layout.addView(newPasswordInput);
        layout.addView(confirmPasswordInput);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("비밀번호 변경")
                .setView(layout)
                .setNegativeButton("취소", (d, which) -> d.dismiss())
                .setPositiveButton("변경", null)
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String currentPassword = currentPasswordInput.getText().toString();
                String newPassword = newPasswordInput.getText().toString();
                String confirmPassword = confirmPasswordInput.getText().toString();

                if (currentPassword.isEmpty() || newPassword.isEmpty()
                        || confirmPassword.isEmpty()) {
                    Toast.makeText(this, "모든 항목을 입력해주세요.", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (newPassword.equals(currentPassword)) {
                    Toast.makeText(
                            this,
                            "현재 비밀번호와 다른 비밀번호를 입력해주세요.",
                            Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                if (!newPassword.equals(confirmPassword)) {
                    Toast.makeText(this, "새 비밀번호가 일치하지 않습니다.", Toast.LENGTH_SHORT).show();
                    return;
                }

                // 중복 변경 요청 방지
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);

                accountExecutor.execute(() -> {
                    boolean changed;

                    try {
                        changed = db.changePassword(
                                userId,
                                currentPassword,
                                newPassword
                        );
                        // [로그인 다른 기기] 서버에도 새 비밀번호 저장. 서버에서 못 바꾸면 이 기기도 되돌림
                        // (서버에 등록 안 된 예전 계정(NOT_ON_SERVER)만 이 기기에서만 바꿈)
                        ServerPassword.Result server = changed
                                ? ServerPassword.update(userId, currentPassword, newPassword)
                                : null;
                        if (server == ServerPassword.Result.NETWORK_ERROR
                                || server == ServerPassword.Result.WRONG_PASSWORD) {
                            db.changePassword(userId, newPassword, currentPassword);
                            changed = false;
                        }
                    } catch (Exception e) {
                        android.util.Log.e("SettingsActivity", "비밀번호 변경 실패", e);
                        changed = false;
                    }

                    boolean result = changed;

                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;

                        if (result) {
                            dialog.dismiss();
                            Toast.makeText(
                                    this,
                                    "비밀번호가 변경되었습니다.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        } else {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            Toast.makeText(
                                    this,
                                    "현재 비밀번호가 올바르지 않거나 변경에 실패했습니다.",
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
                });
            });
        });

        dialog.show();
    }

    // 로그인 제공자에 따른 비밀번호 변경 처리
    private void showChangePasswordDialog() {
        String userId = Session.userId(this);
        String provider = Session.provider(this);

        if (userId == null || userId.isEmpty()) {
            Toast.makeText(
                    this,
                    "로그인 정보를 확인할 수 없습니다.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        // 이메일 로그인: 앱 내부에서 비밀번호 변경
        if (Session.PROVIDER_EMAIL.equals(provider)) {
            showEmailPasswordChangeDialog();
            return;
        }

        // 카카오 로그인: 카카오 계정에서 비밀번호 변경
        if (Session.PROVIDER_KAKAO.equals(provider)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("비밀번호 변경 안내")
                    .setMessage(
                            "카카오 계정으로 로그인한 사용자는 RUNCATCH에서 비밀번호를 변경할 수 없습니다.\n\n" +
                                    "카카오 계정 관리에서 비밀번호를 변경해 주세요."
                    )
                    .setPositiveButton("확인", null)
                    .show();
            return;
        }

        // 구글 로그인: Google 계정에서 비밀번호 변경
        if (Session.PROVIDER_GOOGLE.equals(provider)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("비밀번호 변경 안내")
                    .setMessage(
                            "Google 계정으로 로그인한 사용자는 RUNCATCH에서 비밀번호를 변경할 수 없습니다.\n\n" +
                                    "Google 계정 관리에서 비밀번호를 변경해 주세요."
                    )
                    .setPositiveButton("확인", null)
                    .show();
            return;
        }

        // 로그인 제공자 확인 불가
        new MaterialAlertDialogBuilder(this)
                .setTitle("로그인 정보 확인")
                .setMessage(
                        "로그인 정보를 확인할 수 없습니다.\n" +
                                "다시 로그인한 후 이용해 주세요."
                )
                .setPositiveButton("확인", null)
                .show();
    }

    // 로그아웃 확인 창
    private void showLogoutDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("로그아웃")
                .setMessage("로그아웃하시겠습니까?")
                .setNegativeButton("로그아웃", (dialog, which) -> logout())
                .setPositiveButton("취소", (dialog, which) -> dialog.dismiss())
                .show();
    }


    // 회원 탈퇴 확인 창
    private void showDeleteAccountDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("회원 탈퇴")
                .setMessage(
                        "정말 탈퇴하시겠습니까?\n\n" +
                                "탈퇴하면 다음 데이터가 삭제됩니다.\n" +
                                "• 계정 정보\n" +
                                "• 러닝 기록 및 캐릭터\n" +
                                "• 커뮤니티 활동 데이터\n\n" +
                                "삭제된 데이터는 복구할 수 없습니다."
                )
                .setNegativeButton("취소", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("탈퇴", (dialog, which) -> deleteAccount())
                .show();
    }

    // 실제 회원 탈퇴 처리
    private void deleteAccount() {
        String userId = Session.userId(this);

        if (userId == null || userId.isEmpty()) {
            Toast.makeText(
                    this,
                    "로그인 정보를 확인할 수 없습니다.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        networkExecutor.execute(() -> {
            // 1. 서버 회원 데이터 삭제
            try {
                RunCatchApi.delete(
                        "/users/" + RunCatchApi.encode(userId)
                );

            } catch (RunCatchApi.ApiException e) {
                runOnUiThread(() -> {
                    if (e.code == 404) {
                        Toast.makeText(
                                this,
                                "서버에서 사용자 정보를 찾을 수 없습니다.",
                                Toast.LENGTH_SHORT
                        ).show();
                    } else {
                        Toast.makeText(
                                this,
                                "회원 탈퇴에 실패했습니다. 다시 시도해주세요.",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                });
                return;

            } catch (Exception e) {
                android.util.Log.e(
                        "SettingsActivity",
                        "회원 탈퇴 서버 요청 실패",
                        e
                );

                runOnUiThread(() -> Toast.makeText(
                        this,
                        "서버 연결에 실패했습니다. 잠시 후 다시 시도해주세요.",
                        Toast.LENGTH_SHORT
                ).show());
                return;
            }

            // 2. 서버 삭제 성공 후 로컬 SQLite 데이터 삭제
            accountExecutor.execute(() -> {
                boolean localDeleted;

                try {
                    RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);
                    localDeleted = db.deleteLocalUser(userId);

                } catch (Exception e) {
                    android.util.Log.e(
                            "SettingsActivity",
                            "로컬 회원 데이터 삭제 실패",
                            e
                    );
                    localDeleted = false;
                }

                boolean result = localDeleted;

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;

                    if (result) {
                        // 3. 로컬 데이터 삭제 성공 후 소셜 로그인 상태 정리
                        String provider = Session.provider(this);
                        finishAccountExit(provider, true);

                    } else {
                        Toast.makeText(
                                this,
                                "서버 회원 정보는 삭제됐지만 로컬 데이터 삭제에 실패했습니다. 앱 데이터를 확인해주세요.",
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
            });
        });
    }

    // 로그아웃 및 회원 탈퇴 공통 종료 처리
    private void finishAccountExit(String provider, boolean accountDeleted) {

        Runnable finishExit = () -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;

            // 앱 로그인 세션 제거
            Session.logout(this);

            if (accountDeleted) {
                Toast.makeText(
                        this,
                        "회원 탈퇴가 완료되었습니다.",
                        Toast.LENGTH_SHORT
                ).show();
            }

            // 로그인 화면으로 이동하고 이전 화면 스택 제거
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK |
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
            );

            startActivity(intent);
            finish();
        });

        if (Session.PROVIDER_KAKAO.equals(provider)) {
            // 카카오 로그인 상태 정리
            SocialLogin.logoutFromKakao(this, finishExit);

        } else if (Session.PROVIDER_GOOGLE.equals(provider)) {
            // 구글 인증 상태 정리
            SocialLogin.logoutFromGoogle(this, finishExit);

        } else if (Session.PROVIDER_EMAIL.equals(provider)) {
            // 이메일 로그인은 앱 세션만 정리
            finishExit.run();

        } else {
            // 이전 앱 버전에서 저장된 제공자 정보가 없는 세션
            SocialLogin.logoutFromKakao(this, () ->
                    SocialLogin.logoutFromGoogle(this, finishExit));
        }
    }

    // 실제 로그아웃 처리
    private void logout() {
        String provider = Session.provider(this);
        finishAccountExit(provider, false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        networkExecutor.shutdownNow();
        accountExecutor.shutdownNow();
    }
}
