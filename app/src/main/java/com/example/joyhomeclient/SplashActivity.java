package com.example.joyhomeclient;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.util.JwtUtils;

/**
 * 启动页：本地 token 有效则直接进首页，否则回登录页。
 */
public class SplashActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        route();
    }

    private void route() {
        String token = SessionManager.getToken(this);
        if (!TextUtils.isEmpty(token) && !JwtUtils.isExpired(token)) {
            startActivity(new Intent(this, MainActivity.class));
        } else {
            SessionManager.clear(this);
            startActivity(new Intent(this, LoginActivity.class));
        }
        finish();
    }
}
