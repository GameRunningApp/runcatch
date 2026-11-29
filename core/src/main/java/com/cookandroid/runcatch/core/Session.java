
package com.cookandroid.runcatch.core;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 지금 로그인한 유저 정보.
 * 화면은 유저 ID를 여기서만 받는다.
 * 앱 프로세스가 종료되어도 SharedPreferences에 저장된 세션을 유지한다.
 */
public final class Session {

    private static final String PREFS = "runcatch_session";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_PROVIDER = "provider";

    public static final String PROVIDER_EMAIL = "email";
    public static final String PROVIDER_KAKAO = "kakao";
    public static final String PROVIDER_GOOGLE = "google";

    private Session() {
    }

    // 로그인 성공 시 사용자 ID와 로그인 제공자를 함께 저장
    public static void login(Context context, String userId, String provider) {
        prefs(context).edit()
                .putString(KEY_USER_ID, userId)
                .putString(KEY_PROVIDER, provider)
                .apply();
    }

    // 기존 호출 코드와의 호환성: 제공자가 지정되지 않은 로그인은 이메일 로그인으로 처리
    public static void login(Context context, String userId) {
        login(context, userId, PROVIDER_EMAIL);
    }

    // 로그인한 유저의 user_id. 로그인 전이면 빈 문자열
    public static String userId(Context context) {
        return prefs(context).getString(KEY_USER_ID, "");
    }

    // 현재 로그인 제공자. 이전 버전에서 저장한 세션이면 빈 문자열
    public static String provider(Context context) {
        return prefs(context).getString(KEY_PROVIDER, "");
    }

    // 로그아웃 시 로그인 정보 삭제
    public static void logout(Context context) {
        prefs(context).edit()
                .remove(KEY_USER_ID)
                .remove(KEY_PROVIDER)
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
