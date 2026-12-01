package com.cookandroid.runcatch.remote;

import android.util.Log;

import org.json.JSONObject;

/**
 * [로그인 다른 기기] 서버에 저장된 비밀번호 해시를 바꾸는 요청 (PUT /users/{user_id}/password).
 * 비밀번호 찾기 · 설정 화면 비밀번호 변경 · 예전 계정 비밀번호 올리기에서 같이 쓴다.
 * 네트워크 요청이므로 백그라운드 스레드에서 호출해야 한다.
 */
public final class ServerPassword {

    private static final String TAG = "ServerPassword";

    public enum Result {
        /** 서버에도 바뀜 */
        OK,
        /** 서버에 이 user_id가 없음 (서버 등록 전 예전 계정) → 이 기기에서만 바꿈 */
        NOT_ON_SERVER,
        /** 서버에 연결하지 못함 */
        NETWORK_ERROR
    }

    private ServerPassword() {
    }

    public static Result update(String userId, String newPassword) {
        if (userId == null || userId.isEmpty()) return Result.NOT_ON_SERVER;
        try {
            JSONObject body = new JSONObject();
            body.put("password", newPassword);
            RunCatchApi.put("/users/" + RunCatchApi.encode(userId) + "/password", body);
            return Result.OK;
        } catch (RunCatchApi.ApiException e) {
            Log.e(TAG, "서버 비밀번호 변경 실패: " + e.code, e);
            return e.code == 404 ? Result.NOT_ON_SERVER : Result.NETWORK_ERROR;
        } catch (Exception e) {
            Log.e(TAG, "서버 비밀번호 변경 실패", e);
            return Result.NETWORK_ERROR;
        }
    }
}
