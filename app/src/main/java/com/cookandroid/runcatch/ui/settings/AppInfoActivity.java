
package com.cookandroid.runcatch.ui.settings;

import android.os.Bundle;
import android.widget.TextView;

import com.cookandroid.runcatch.BuildConfig;
import com.cookandroid.runcatch.R;
import com.cookandroid.runcatch.ui.common.BaseActivity;

public class AppInfoActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 앱 정보 화면 출력
        setContentViewEdgeToEdge(R.layout.activity_app_info, R.id.appInfoRoot);

        // 뒤로 가기 버튼
        TextView backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // 실제 앱 버전 표시
        TextView versionText = findViewById(R.id.versionText);
        versionText.setText("Version " + BuildConfig.VERSION_NAME);
    }
}
