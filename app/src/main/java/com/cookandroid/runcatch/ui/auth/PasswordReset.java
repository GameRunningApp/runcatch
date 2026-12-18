package com.cookandroid.runcatch.ui.auth;

import com.cookandroid.runcatch.BuildConfig;
import com.cookandroid.runcatch.core.local.RunCatchDbHelper;
import com.cookandroid.runcatch.remote.RunCatchApi;

import android.app.Activity;
import android.text.InputType;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONObject;

/**
 * 비밀번호 찾기 (로그인 화면의 "비밀번호를 잊으셨나요?").
 *
 * ① 메일 입력 → 서버가 6자리 인증번호를 만들어 메일로 발송 (가입 안 된 메일이면 안내)
 * → ② 인증번호 입력 → 서버가 1회용 reset_token 발급 (5번 틀리면 10분 잠금)
 * → ③ 새 비밀번호를 토큰과 함께 서버에 저장 (이전과 같은 비밀번호는 불가), 이 기기 user 테이블도 변경
 *
 * 서버 API : POST /password-reset/request · verify · confirm (server/routers/password_reset.py)
 * server로 시작하는 메서드는 네트워크 요청이라 call()로 백그라운드에서 부른다.
 */
final class PasswordReset {

    /** 비밀번호를 바꾼 뒤 로그인 화면에 이메일을 채우도록 알려줌 */
    interface Listener {
        void onPasswordChanged(String email);
    }

    /** 백그라운드에서 실행할 서버 요청 */
    private interface ServerCall {
        void run() throws Exception;
    }

    private static final String TAG = "PasswordReset";

    private static final int CODE_LENGTH = 6;
    private static final int PASSWORD_MIN_LENGTH = 8;

    private final Activity activity;
    private final RunCatchDbHelper db;
    private final Listener listener;

    private String email;
    private String resetToken;   // 인증번호가 맞으면 서버가 주는 1회용 토큰

    private PasswordReset(Activity activity, Listener listener) {
        this.activity = activity;
        this.db = RunCatchDbHelper.getInstance(activity);
        this.listener = listener;
    }

    /** 비밀번호 찾기 시작. prefillEmail : 로그인 화면에 입력돼 있던 이메일 */
    static void start(Activity activity, String prefillEmail, Listener listener) {
        // 출시용 빌드에서는 열지 않음 (인증번호를 화면에 띄우는 테스트 방식이라서). LoginActivity에서도 버튼을 숨김
        if (!BuildConfig.DEBUG) return;
        new PasswordReset(activity, listener).showEmailDialog(prefillEmail);
    }

    // ===== 화면 (대화상자 3단계) =====

    /** ① 메일 입력 */
    private void showEmailDialog(String prefillEmail) {
        EditText input = input("가입한 이메일",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setText(prefillEmail);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("비밀번호 찾기")
                .setMessage("가입한 이메일로 6자리 인증번호를 보내드려요")
                .setView(wrap(input))
                .setPositiveButton("인증번호 받기", null)
                .setNegativeButton("취소", null)
                .show();

        // 입력이 잘못됐을 때 창이 닫히지 않도록 확인 버튼을 직접 처리
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!Patterns.EMAIL_ADDRESS.matcher(value).matches()) {
                input.setError("이메일 형식이 올바르지 않습니다");
                return;
            }
            // 가입된 메일이면 서버가 인증번호를 메일로 보냄
            call(v, () -> serverSendMail(value), () -> {
                dialog.dismiss();
                email = value;
                showCodeDialog();
            }, message -> input.setError(message));
        });
    }

    /** ② 인증번호 입력 */
    private void showCodeDialog() {
        EditText input = input("6자리 인증번호", InputType.TYPE_CLASS_NUMBER);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("인증번호 입력")
                .setMessage(email + "(으)로 보낸 인증번호를 10분 안에 입력해 주세요")
                .setView(wrap(input))
                .setPositiveButton("확인", null)
                .setNeutralButton("다시 받기", null)
                .setNegativeButton("취소", null)
                .show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (value.length() != CODE_LENGTH) {
                input.setError("6자리 숫자를 입력하세요");
                return;
            }
            // 틀려도 새 번호를 자동으로 보내지 않음 (5번 틀리면 서버가 잠금)
            call(v, () -> serverCheckCode(value), () -> {
                dialog.dismiss();
                showNewPasswordDialog();
            }, message -> {
                input.setText("");
                input.setError(message);
            });
        });

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            input.setText("");
            call(v, () -> serverSendMail(email),
                    () -> Toast.makeText(activity, "새 인증번호를 보냈어요", Toast.LENGTH_SHORT).show(),
                    message -> input.setError(message));
        });
    }

    /** ③ 인증 성공 → 새 비밀번호 저장 */
    private void showNewPasswordDialog() {
        EditText password = input("새 비밀번호 (8자 이상, 영문 + 숫자)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText confirm = input("새 비밀번호 확인",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(password);
        box.addView(confirm);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("새 비밀번호 설정")
                .setView(wrap(box))
                .setPositiveButton("변경", null)
                .setNegativeButton("취소", null)
                .setCancelable(false)
                .show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newPassword = password.getText().toString();
            if (!isValidPassword(newPassword)) {
                password.setError("8자 이상, 영문과 숫자를 포함하세요");
                return;
            }
            if (!newPassword.equals(confirm.getText().toString())) {
                confirm.setError("비밀번호가 일치하지 않습니다");
                return;
            }
            // 이전과 같은 비밀번호면 거절 (인증은 그대로 두어 바로 다시 입력 가능)
            if (serverIsSamePassword(email, newPassword)) {
                password.setError("이전과 같은 비밀번호는 사용할 수 없어요");
                return;
            }
            // 서버에 먼저 저장하고, 성공하면 이 기기 user 테이블도 변경
            // (다른 기기에서 가입해 이 기기에 계정이 없으면 서버만 바뀜 → 서버 로그인으로 들어옴)
            call(v, () -> serverChangePassword(newPassword), () -> {
                db.updatePassword(email, newPassword);
                dialog.dismiss();
                Toast.makeText(activity, "비밀번호가 변경되었어요. 새 비밀번호로 로그인해 주세요",
                        Toast.LENGTH_LONG).show();
                listener.onPasswordChanged(email);
            }, message -> Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
        });
    }

    /** 회원가입 화면(SignUpActivity)과 같은 규칙 : 8자 이상, 영문 · 숫자 포함 */
    private boolean isValidPassword(String value) {
        if (value.length() < PASSWORD_MIN_LENGTH) return false;
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : value.toCharArray()) {
            if (Character.isLetter(c)) hasLetter = true;
            else if (Character.isDigit(c)) hasDigit = true;
        }
        return hasLetter && hasDigit;
    }

    private EditText input(String hint, int inputType) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setInputType(inputType);
        input.setSingleLine(true);
        return input;
    }

    /** 대화상자 안 입력칸 좌우 여백 */
    private FrameLayout wrap(View view) {
        int side = (int) (24 * activity.getResources().getDisplayMetrics().density);
        FrameLayout frame = new FrameLayout(activity);
        frame.setPadding(side, 0, side, 0);
        frame.addView(view);
        return frame;
    }

    // ===== 서버 요청 (백그라운드 스레드에서 호출) =====

    /** server 메서드를 백그라운드에서 실행하고 결과를 화면 스레드로 (그동안 버튼은 비활성) */
    private void call(View button, ServerCall request, Runnable onSuccess,
                      java.util.function.Consumer<String> onError) {
        button.setEnabled(false);
        new Thread(() -> {
            String error = null;
            try {
                request.run();
            } catch (Exception e) {
                Log.e(TAG, "비밀번호 찾기 서버 요청 실패", e);
                error = errorMessage(e);
            }
            String finalError = error;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                button.setEnabled(true);
                if (finalError == null) onSuccess.run();
                else onError.accept(finalError);
            });
        }).start();
    }

    /** 서버 detail 값(server/routers/password_reset.py) → 안내 문구 */
    private static String errorMessage(Exception e) {
        if (!(e instanceof RunCatchApi.ApiException)) return "서버에 연결하지 못했어요";
        switch (e.getMessage()) {
            case "user_not_found": return "가입되지 않은 이메일이에요. 회원가입을 먼저 해 주세요";
            case "too_soon": return "인증번호는 1분에 한 번만 받을 수 있어요";
            case "code_locked": return "5번 틀려서 잠겼어요. 10분 뒤에 다시 시도해 주세요";
            case "code_expired": return "인증번호가 만료되었어요. 다시 받아 주세요";
            case "wrong_code": return "인증번호가 맞지 않아요";
            case "invalid_token": return "인증 시간이 지났어요. 처음부터 다시 해 주세요";
            case "mail_failed": return "메일을 보내지 못했어요. 잠시 뒤 다시 시도해 주세요";
            default: return "요청을 처리하지 못했어요";
        }
    }

    /** ① 서버가 6자리 인증번호를 만들어 저장하고 메일로 보냄 */
    private void serverSendMail(String mail) throws Exception {
        RunCatchApi.post("/password-reset/request", new JSONObject().put("mail", mail));
    }

    /** ② 인증번호 확인 → 1회용 reset_token 받기 */
    private void serverCheckCode(String value) throws Exception {
        JSONObject body = new JSONObject().put("mail", email).put("code", value);
        resetToken = RunCatchApi.post("/password-reset/verify", body).getString("reset_token");
    }

    /** 새 비밀번호가 지금 비밀번호와 같은지 (이 기기에 계정이 있을 때만 확인 가능) */
    private boolean serverIsSamePassword(String mail, String newPassword) {
        return db.findUserId(mail, newPassword) != null;
    }

    /** ③ 토큰이 맞을 때만 서버가 비밀번호를 바꿈 */
    private void serverChangePassword(String newPassword) throws Exception {
        JSONObject body = new JSONObject().put("reset_token", resetToken).put("password", newPassword);
        RunCatchApi.post("/password-reset/confirm", body);
    }
}
