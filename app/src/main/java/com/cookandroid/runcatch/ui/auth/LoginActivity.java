package com.cookandroid.runcatch.ui.auth;

import com.cookandroid.runcatch.BuildConfig;
import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.core.Session;
import com.cookandroid.runcatch.core.local.RunCatchDbHelper;
import com.cookandroid.runcatch.remote.RunCatchApi;
import com.cookandroid.runcatch.remote.ServerPassword;
import com.cookandroid.runcatch.ui.common.BaseActivity;
import com.cookandroid.runcatch.ui.home.MainActivity;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;


/**
 *   화면 여백 코드는 BaseActivity.applyInputScreenInsets()로 옮김
 *   임시 유저 "aaa"에 덮어쓰던 로그인을 user 테이블 비교 + Session.login()으로 바꿈
 *   간편 로그인(카카오 · 구글) : 처음이면 닉네임을 정해 서버(POST /users) · user 테이블에 가입, 이후엔 바로 로그인
 *   비밀번호 찾기 : PasswordReset (서버 역할은 그 안에 하드코딩)
 *   [로그인 다른 기기] 이메일 로그인은 서버(POST /users/login)에서 확인하고,
 *   간편 로그인은 이 기기 DB에 없으면 서버(POST /users/lookup)에서 찾아 이 기기 user 테이블에 복원
 *   → 다른 기기에서 가입한 계정으로도 로그인됨 (두 기기가 같은 서버에 연결되어 있어야 함)
 */
public class LoginActivity extends BaseActivity {

    private static final String TAG = "LoginActivity";
    // 회원가입 화면(SignUpActivity)과 같은 닉네임 규칙
    private static final int NICKNAME_MIN_LENGTH = 2;
    private static final int NICKNAME_MAX_LENGTH = 10;

    private EditText emailEditText;
    private EditText passwordEditText;
    private Button loginButton;

    private final ActivityResultLauncher<Intent> signUpLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String email = result.getData().getStringExtra(SignUpActivity.EXTRA_EMAIL);
                    emailEditText.setText(email);
                    passwordEditText.setText("");
                    passwordEditText.requestFocus();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 기존 로그인 세션 확인
        String savedUserId = Session.userId(this);
        if (savedUserId != null && !savedUserId.trim().isEmpty()) {
            if (RunCatchDbHelper.getInstance(this).isUserIdTaken(savedUserId)) {
                Intent intent = new Intent(LoginActivity.this, MainActivity.class);
                startActivity(intent);
                finish();
                return;
            }
            Session.logout(this);
        }

        setContentView(R.layout.activity_login);

        applyInputScreenInsets(R.id.rootLayout);

        emailEditText = findViewById(R.id.emailEditText);
        passwordEditText = findViewById(R.id.passwordEditText);

        loginButton = findViewById(R.id.loginButton);

        loginButton.setOnClickListener(v -> login());

        passwordEditText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                login();
                return true;
            }
            return false;
        });

        // 간편 로그인 (카카오 · 구글)
        Button kakaoLoginButton = findViewById(R.id.kakaoLoginButton);
        kakaoLoginButton.setOnClickListener(v ->
                SocialLogin.loginWithKakao(this, socialLoginCallback("카카오")));

        Button googleLoginButton = findViewById(R.id.googleLoginButton);
        googleLoginButton.setOnClickListener(v ->
                SocialLogin.loginWithGoogle(this, socialLoginCallback("구글")));

        // 비밀번호 찾기 → 바꾸고 나면 이메일을 채우고 비밀번호 입력으로
        // 출시용(release) 빌드에서는 숨김 : 메일 발송 서버가 아직 없어서 인증번호를 화면에 띄우는
        // 테스트 방식이라, 이메일만 알면 남의 비밀번호를 바꿀 수 있음. 메일 발송을 붙이면 다시 보이게 할 것
        TextView forgotPasswordText = findViewById(R.id.forgotPasswordText);
        if (BuildConfig.DEBUG) {
            forgotPasswordText.setOnClickListener(v ->
                    PasswordReset.start(this, emailEditText.getText().toString().trim(), email -> {
                        emailEditText.setText(email);
                        passwordEditText.setText("");
                        passwordEditText.requestFocus();
                    }));
        } else {
            forgotPasswordText.setVisibility(View.GONE);
        }

        TextView signUpText = findViewById(R.id.signUpText);

        signUpText.setOnClickListener(v ->
                signUpLauncher.launch(new Intent(this, SignUpActivity.class)));
    }

    private void login() {
        String email = emailEditText.getText().toString().trim();
        String password = passwordEditText.getText().toString();

        if (email.isEmpty()) {
            emailEditText.setError("이메일을 입력하세요");
            emailEditText.requestFocus();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.setError("이메일 형식이 올바르지 않습니다");
            emailEditText.requestFocus();
            return;
        }

        if (password.isEmpty()) {
            passwordEditText.setError("비밀번호를 입력하세요");
            passwordEditText.requestFocus();
            return;
        }

        String localUserId = RunCatchDbHelper.getInstance(this).findUserId(email, password);
        if (localUserId != null) {
            new Thread(() -> syncPasswordToServer(localUserId, email, password)).start();
            goHome(localUserId, Session.PROVIDER_EMAIL);
            return;
        }

        loginButton.setEnabled(false);
        new Thread(() -> {
            ServerAccount account = loginOnServer(email, password);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                loginButton.setEnabled(true);
                onEmailLoginResult(email, password, account);
            });
        }).start();
    }

    private void syncPasswordToServer(String userId, String email, String password) {
        ServerAccount account = loginOnServer(email, password);
        if (!account.networkError && account.userId == null) {
            ServerPassword.update(userId, password);
        }
    }

    private void onEmailLoginResult(String email, String password, ServerAccount account) {
        RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);

        if (account.networkError) {
            Toast.makeText(this, "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (account.userId == null) {
            Toast.makeText(this, "이메일 또는 비밀번호가 올바르지 않습니다", Toast.LENGTH_SHORT).show();
            return;
        }

        if (db.findUserIdByMail(email) == null) {
            // 다른 기기에서 가입한 계정 → 이 기기 user 테이블에 복원
            if (!db.insertUser(email, account.userId, account.nickname, password)) {
                Toast.makeText(this, "로그인 정보를 저장하지 못했습니다", Toast.LENGTH_SHORT).show();
                return;
            }
        } else {
            // 다른 기기에서 비밀번호를 바꿨을 수 있으므로 이 기기 DB도 서버와 같게 맞춤
            db.updatePassword(email, password);
        }
        goHome(account.userId, Session.PROVIDER_EMAIL);
    }

    /** 서버 계정 확인 결과. 계정이 없거나 틀리면 userId == null, 연결 실패면 networkError */
    private static class ServerAccount {
        final String userId;
        final String nickname;
        final boolean networkError;

        ServerAccount(String userId, String nickname, boolean networkError) {
            this.userId = userId;
            this.nickname = nickname;
            this.networkError = networkError;
        }

        static ServerAccount notFound() {
            return new ServerAccount(null, null, false);
        }

        static ServerAccount network() {
            return new ServerAccount(null, null, true);
        }
    }

    /** POST /users/login : 맞으면 user_id · 닉네임, 401이면 notFound */
    private ServerAccount loginOnServer(String email, String password) {
        try {
            JSONObject body = new JSONObject();
            body.put("mail", email);
            body.put("password", password);
            JSONObject response = RunCatchApi.post("/users/login", body);
            return new ServerAccount(response.getString("user_id"), response.getString("nickname"), false);
        } catch (RunCatchApi.ApiException e) {
            Log.e(TAG, "서버 로그인 실패: " + e.code, e);
            return e.code == 401 || e.code == 422 ? ServerAccount.notFound() : ServerAccount.network();
        } catch (Exception e) {
            Log.e(TAG, "서버 로그인 실패", e);
            return ServerAccount.network();
        }
    }

    /** POST /users/lookup : 다른 기기에서 가입한 간편 로그인 계정 찾기. 없으면(404) notFound */
    private ServerAccount lookupOnServer(String mail) {
        try {
            JSONObject body = new JSONObject();
            body.put("mail", mail);
            JSONObject response = RunCatchApi.post("/users/lookup", body);
            return new ServerAccount(response.getString("user_id"), response.getString("nickname"), false);
        } catch (RunCatchApi.ApiException e) {
            Log.e(TAG, "서버 계정 찾기 실패: " + e.code, e);
            return e.code == 404 || e.code == 422 ? ServerAccount.notFound() : ServerAccount.network();
        } catch (Exception e) {
            Log.e(TAG, "서버 계정 찾기 실패", e);
            return ServerAccount.network();
        }
    }


    /**
     * 로그인 성공 → 사용자 ID와 로그인 제공자를 세션에 저장 후 홈으로
     */
    private void goHome(String userId, String provider) {
        Session.login(this, userId, provider);

        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        startActivity(intent);
        finish();
    }


    // ===== 간편 로그인 (카카오 · 구글) =====

    /** 카카오 · 구글 로그인 결과 : 성공하면 계정 확인, 취소하면 그대로, 실패하면 안내 */
    private SocialLogin.Callback socialLoginCallback(String providerName) {
        return new SocialLogin.Callback() {
            @Override
            public void onSuccess(SocialLogin.SocialAccount account) {
                if (isFinishing() || isDestroyed()) return;
                onSocialAccount(account, providerName);
            }

            @Override
            public void onCancel() {
                // 사용자가 로그인 창을 닫음 → 로그인 화면 그대로
            }

            @Override
            public void onFailure(String message) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        };
    }

    /**
     * 이미 가입한 간편 로그인 계정이면 바로 로그인, 처음이면 닉네임을 정해 가입.
     * 이 기기 DB에 없으면 서버에서 먼저 찾아서, 다른 기기에서 가입한 계정이면 복원 후 로그인
     */
    private void onSocialAccount(SocialLogin.SocialAccount account, String providerName) {
        String userId = RunCatchDbHelper.getInstance(this).findUserIdByMail(account.loginMail);
        if (userId != null) {
            Toast.makeText(this, providerName + " 계정으로 로그인했어요",
                    Toast.LENGTH_SHORT).show();
            goHome(userId, account.provider);
            return;
        }

        new Thread(() -> {
            ServerAccount found = lookupOnServer(account.loginMail);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (found.networkError) {
                    Toast.makeText(this, "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (found.userId != null) {
                    restoreSocialAccount(account, providerName, found);
                    return;
                }
                showSocialNicknameDialog(account, providerName);
            });
        }).start();
    }

    /** 다른 기기에서 가입한 간편 로그인 계정 → 이 기기 user 테이블에 저장하고 로그인 */
    private void restoreSocialAccount(SocialLogin.SocialAccount account, String providerName,
                                      ServerAccount found) {
        if (!RunCatchDbHelper.getInstance(this)
                .insertSocialUser(account.loginMail, found.userId, found.nickname)) {
            Toast.makeText(this, "로그인 정보를 저장하지 못했습니다", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, found.nickname + "님, " + providerName + " 계정으로 로그인했어요",
                Toast.LENGTH_SHORT).show();
        goHome(found.userId, account.provider);
    }

    /** 처음 간편 로그인 : 닉네임을 정하면 서버에서 user_id를 생성하고 user 테이블에 가입 */
    private void showSocialNicknameDialog(SocialLogin.SocialAccount account, String providerName) {
        EditText input = new EditText(this);
        input.setHint("닉네임 (2~10자)");
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        String suggested = account.nickname.trim();
        input.setText(suggested.length() > NICKNAME_MAX_LENGTH
                ? suggested.substring(0, NICKNAME_MAX_LENGTH) : suggested);

        int side = (int) (24 * getResources().getDisplayMetrics().density);
        FrameLayout frame = new FrameLayout(this);
        frame.setPadding(side, 0, side, 0);
        frame.addView(input);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(providerName + " 계정으로 가입")
                .setMessage("런캐치에서 쓸 닉네임을 정해 주세요")
                .setView(frame)
                .setPositiveButton("가입하기", null)
                .setNegativeButton("취소", null)
                .show();

        // 입력이 잘못됐을 때 창이 닫히지 않도록 확인 버튼을 직접 처리
        Button joinButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        joinButton.setOnClickListener(v -> {
            String nickname = input.getText().toString().trim();
            if (nickname.length() < NICKNAME_MIN_LENGTH || nickname.length() > NICKNAME_MAX_LENGTH) {
                input.setError("닉네임은 2~10자로 입력하세요");
                return;
            }
            RunCatchDbHelper db = RunCatchDbHelper.getInstance(this);

            // 회원가입 화면과 같이 서버에 먼저 등록해서 다른 폰과 닉네임 · 이메일이 겹치지 않게 함
            joinButton.setEnabled(false);
            new Thread(() -> {
                RegistrationResult result = registerOnServer(nickname, account.loginMail);

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;

                    joinButton.setEnabled(true);

                    if ("nickname_taken".equals(result.error)) {
                        input.setError("이미 사용 중인 닉네임입니다");
                        return;
                    }

                    if ("mail_taken".equals(result.error)) {
                        // 그 사이 다른 기기에서 가입됨 → 막지 않고 서버 계정을 찾아 로그인
                        dialog.dismiss();
                        new Thread(() -> {
                            ServerAccount found = lookupOnServer(account.loginMail);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (found.userId != null) {
                                    restoreSocialAccount(account, providerName, found);
                                } else {
                                    Toast.makeText(this, "이 계정은 다른 기기에서 이미 가입되어 있어요",
                                            Toast.LENGTH_SHORT).show();
                                }
                            });
                        }).start();
                        return;
                    }

                    if (result.error != null) {
                        Toast.makeText(this, "서버에 연결하지 못해 가입할 수 없습니다",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (!db.insertSocialUser(account.loginMail, result.userId, nickname)) {
                        Toast.makeText(this, "가입에 실패했습니다", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    dialog.dismiss();
                    Toast.makeText(this, nickname + "님, " + providerName + " 계정으로 가입했어요!",
                            Toast.LENGTH_SHORT).show();

                    goHome(result.userId, account.provider);
                });
            }).start();
        });
    }

    private static class RegistrationResult {
        final String userId;
        final String error;

        RegistrationResult(String userId, String error) {
            this.userId = userId;
            this.error = error;
        }
    }

    private RegistrationResult registerOnServer(String nickname, String mail) {
        try {
            JSONObject body = new JSONObject();
            body.put("nickname", nickname);
            body.put("mail", mail);

            JSONObject response = RunCatchApi.post("/users", body);
            String userId = response.getString("user_id");

            return new RegistrationResult(userId, null);

        } catch (RunCatchApi.ApiException e) {
            Log.e(TAG, "서버 회원 등록 실패: " + e.code, e);
            return new RegistrationResult(null,
                    e.code == 409 ? e.getMessage() : "network");

        } catch (Exception e) {
            Log.e(TAG, "서버 회원 등록 실패", e);
            return new RegistrationResult(null, "network");
        }
    }
}
