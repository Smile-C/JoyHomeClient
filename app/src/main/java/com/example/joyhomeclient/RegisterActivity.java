package com.example.joyhomeclient;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.RegisterRequest;
import com.example.joyhomeclient.data.ProfileCache;
import com.example.joyhomeclient.network.ApiClient;

import java.io.IOException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RegisterActivity extends BaseActivity {

    private EditText etName;
    private EditText etPhone;
    private EditText etPassword;
    private EditText etConfirmPassword;
    private EditText etInviteCode;
    private RadioGroup rgGender;
    private Button btnRegister;
    private Call<ApiResponse<Void>> registerCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        applyInsets(findViewById(R.id.content));
        bindViews();
    }

    private void bindViews() {
        etName = findViewById(R.id.et_name);
        etPhone = findViewById(R.id.et_phone);
        etPassword = findViewById(R.id.et_password);
        etConfirmPassword = findViewById(R.id.et_confirm_password);
        etInviteCode = findViewById(R.id.et_invite_code);
        rgGender = findViewById(R.id.rg_gender);
        btnRegister = findViewById(R.id.btn_register);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.tv_go_login).setOnClickListener(v -> finish());
        btnRegister.setOnClickListener(v -> attemptRegister());
        etConfirmPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptRegister();
                return true;
            }
            return false;
        });
    }

    private void attemptRegister() {
        if (!btnRegister.isEnabled()) {
            return;
        }
        String name = etName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String password = etPassword.getText().toString();
        String confirmPassword = etConfirmPassword.getText().toString();
        String inviteCode = etInviteCode.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);

        etName.setError(null);
        etPhone.setError(null);
        etPassword.setError(null);
        etConfirmPassword.setError(null);

        if (TextUtils.isEmpty(name)) {
            etName.setError(getString(R.string.error_name_required));
            etName.requestFocus();
            return;
        }
        if (name.length() > 50) {
            etName.setError(getString(R.string.error_name_too_long));
            etName.requestFocus();
            return;
        }
        if (!isValidPhone(phone)) {
            etPhone.setError(getString(R.string.error_phone_invalid));
            etPhone.requestFocus();
            return;
        }
        if (password.length() < 6 || password.length() > 32) {
            etPassword.setError(getString(R.string.error_password_length));
            etPassword.requestFocus();
            return;
        }
        if (!password.equals(confirmPassword)) {
            etConfirmPassword.setError(getString(R.string.error_password_mismatch));
            etConfirmPassword.requestFocus();
            return;
        }

        int checkedGenderId = rgGender.getCheckedRadioButtonId();
        if (checkedGenderId != R.id.rb_male && checkedGenderId != R.id.rb_female) {
            Toast.makeText(this, R.string.error_gender_required, Toast.LENGTH_SHORT).show();
            return;
        }
        int gender = checkedGenderId == R.id.rb_male ? 1 : 2;

        register(name, gender, phone, password, inviteCode);
    }

    private void register(String name, int gender, String phone, String password, String inviteCode) {
        setLoading(true);
        registerCall = ApiClient.getAuthApi(this).register(
                new RegisterRequest(name, gender, phone, password, TextUtils.isEmpty(inviteCode)
                        ? null : inviteCode));
        registerCall.enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                   @NonNull Response<ApiResponse<Void>> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoading(false);

                ApiResponse<Void> body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()) {
                    ProfileCache.saveDraft(RegisterActivity.this, name, gender, phone);
                    Toast.makeText(RegisterActivity.this,
                            R.string.register_success, Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                String message = body == null ? null : body.getMessage();
                Toast.makeText(RegisterActivity.this,
                        TextUtils.isEmpty(message)
                                ? getString(R.string.error_register_failed)
                                : message,
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<Void>> call,
                                  @NonNull Throwable t) {
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                setLoading(false);
                Toast.makeText(RegisterActivity.this,
                        t instanceof IOException
                                ? getString(R.string.error_network)
                                : getString(R.string.error_register_failed),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        btnRegister.setEnabled(!loading);
        btnRegister.setText(loading ? R.string.registering : R.string.action_register);
    }

    @Override
    protected void onDestroy() {
        if (registerCall != null) {
            registerCall.cancel();
        }
        super.onDestroy();
    }
}
