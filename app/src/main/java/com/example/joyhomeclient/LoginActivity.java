package com.example.joyhomeclient;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.joyhomeclient.data.ServerConfig;
import com.example.joyhomeclient.data.ProfileCache;
import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.LoginRequest;
import com.example.joyhomeclient.network.ApiClient;

import java.io.IOException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends BaseActivity {

    private EditText etPhone;
    private EditText etPassword;
    private Button btnLogin;
    private TextView tvServerConfig;
    private Call<ApiResponse<String>> loginCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        applyInsets(findViewById(R.id.content));
        bindViews();
    }

    private void bindViews() {
        etPhone = findViewById(R.id.et_phone);
        etPassword = findViewById(R.id.et_password);
        btnLogin = findViewById(R.id.btn_login);

        btnLogin.setOnClickListener(v -> attemptLogin());
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });
        findViewById(R.id.tv_go_register).setOnClickListener(
                v -> startActivity(new Intent(this, RegisterActivity.class)));

        tvServerConfig = findViewById(R.id.tv_server_config);
        refreshServerConfigText();
        tvServerConfig.setOnClickListener(v -> showServerDialog());
    }

    private void attemptLogin() {
        if (!btnLogin.isEnabled()) {
            return;
        }
        String phone = etPhone.getText().toString().trim();
        String password = etPassword.getText().toString();

        etPhone.setError(null);
        etPassword.setError(null);

        if (!isValidPhone(phone)) {
            etPhone.setError(getString(R.string.error_phone_invalid));
            etPhone.requestFocus();
            return;
        }
        if (password.length() < 6) {
            etPassword.setError(getString(R.string.error_password_short));
            etPassword.requestFocus();
            return;
        }

        login(phone, password);
    }

    private void login(String phone, String password) {
        setLoading(true);
        loginCall = ApiClient.getAuthApi(this).login(new LoginRequest(phone, password));
        loginCall.enqueue(new Callback<ApiResponse<String>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<String>> call,
                                   @NonNull Response<ApiResponse<String>> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoading(false);

                ApiResponse<String> body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()) {
                    String token = body.getData();
                    if (!TextUtils.isEmpty(token)) {
                        SessionManager.saveToken(LoginActivity.this, token);
                        ProfileCache.setActivePhone(LoginActivity.this, phone);
                        startActivity(new Intent(LoginActivity.this, MainActivity.class));
                        finish();
                        return;
                    }
                }
                String message = body == null ? null : body.getMessage();
                Toast.makeText(LoginActivity.this,
                        TextUtils.isEmpty(message)
                                ? getString(R.string.error_login_failed)
                                : message,
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<String>> call,
                                  @NonNull Throwable t) {
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                setLoading(false);
                Toast.makeText(LoginActivity.this,
                        t instanceof IOException
                                ? getString(R.string.error_network)
                                : getString(R.string.error_login_failed),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? R.string.logging_in : R.string.action_login);
    }

    private void refreshServerConfigText() {
        tvServerConfig.setText(getString(
                R.string.server_config_prefix, ServerConfig.getBaseUrl(this)));
    }

    private void showServerDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setText(ServerConfig.getBaseUrl(this));
        input.setSelection(input.getText().length());

        int horizontalPadding = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout container = new FrameLayout(this);
        container.setPadding(horizontalPadding, 0, horizontalPadding, 0);
        container.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle(R.string.server_config_title)
                .setMessage(R.string.server_config_message)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    String normalized = ServerConfig.normalize(input.getText().toString());
                    if (normalized == null) {
                        Toast.makeText(LoginActivity.this,
                                R.string.server_config_invalid, Toast.LENGTH_LONG).show();
                        return;
                    }
                    ServerConfig.setBaseUrl(LoginActivity.this, normalized);
                    refreshServerConfigText();
                    Toast.makeText(LoginActivity.this,
                            getString(R.string.server_config_saved, normalized),
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    @Override
    protected void onDestroy() {
        if (loginCall != null) {
            loginCall.cancel();
        }
        super.onDestroy();
    }
}
