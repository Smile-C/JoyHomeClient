package com.example.joyhomeclient;

import android.app.DatePickerDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.IntentCompat;

import com.example.joyhomeclient.data.PresenceManager;
import com.example.joyhomeclient.data.ProfileEvents;
import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.UpdateUserRequest;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.network.ApiClient;
import com.example.joyhomeclient.util.BirthTimeFormat;
import com.bumptech.glide.Glide;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Date;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * 编辑资料页：修改姓名、性别、生日、家庭关系、备注和头像图片。
 * 服务端 PUT /api/users/me 为整体覆盖式提交，因此保存时一次性提交全部字段，
 * 空的可选项提交 null 表示清除。
 */
public class EditProfileActivity extends BaseActivity {

    public static final String EXTRA_USER = "extra_user";
    public static final String EXTRA_UPDATED_USER = "extra_updated_user";

    private EditText etName;
    private RadioGroup rgGender;
    private TextView tvBirth;
    private TextView btnClearBirth;
    private EditText etRelation;
    private EditText etRemark;
    private ImageView ivAvatarPreview;
    private TextView tvAvatarPlaceholder;
    private TextView btnClearAvatar;
    private Button btnSave;

    private Call<ApiResponse<User>> updateCall;
    private Call<ApiResponse<String>> uploadAvatarCall;

    private Uri selectedAvatarUri;

    private String currentAvatarUrl;

    private boolean avatarCleared;

    private final ActivityResultLauncher<String> avatarPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) {
                    return;
                }
                selectedAvatarUri = uri;
                avatarCleared = false;
                showAvatarPreview(uri);
            });

    /** 已选生日；null 表示未设置，保存时提交 null 清除。 */
    @Nullable
    private Calendar birthCalendar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_profile);
        applyInsets(findViewById(R.id.content));

        User user = IntentCompat.getSerializableExtra(getIntent(), EXTRA_USER, User.class);
        if (user == null) {
            Toast.makeText(this, R.string.edit_profile_load_failed, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        bindViews();
        fillForm(user);
    }

    private void bindViews() {
        etName = findViewById(R.id.et_name);
        rgGender = findViewById(R.id.rg_gender);
        tvBirth = findViewById(R.id.et_birth);
        btnClearBirth = findViewById(R.id.btn_clear_birth);
        etRelation = findViewById(R.id.et_relation);
        etRemark = findViewById(R.id.et_remark);
        ivAvatarPreview = findViewById(R.id.iv_avatar_preview);
        tvAvatarPlaceholder = findViewById(R.id.tv_avatar_placeholder);
        btnClearAvatar = findViewById(R.id.btn_clear_avatar);
        btnSave = findViewById(R.id.btn_save);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        tvBirth.setOnClickListener(v -> showBirthPicker());
        btnClearBirth.setOnClickListener(v -> setBirth(null));
        findViewById(R.id.btn_choose_avatar).setOnClickListener(
                v -> avatarPicker.launch("image/*"));
        btnClearAvatar.setOnClickListener(v -> {
            selectedAvatarUri = null;
            avatarCleared = true;
            showAvatarPlaceholder(etName.getText().toString());
        });
        btnSave.setOnClickListener(v -> attemptSave());
    }

    private void fillForm(@NonNull User user) {
        etName.setText(user.getName());
        if (user.getGender() == 1) {
            rgGender.check(R.id.rb_male);
        } else if (user.getGender() == 2) {
            rgGender.check(R.id.rb_female);
        } else {
            rgGender.clearCheck();
        }
        etRelation.setText(user.getRelation());
        etRemark.setText(user.getRemark());
        currentAvatarUrl = user.getAvatar();
        avatarCleared = false;
        if (TextUtils.isEmpty(currentAvatarUrl)) {
            showAvatarPlaceholder(user.getName());
        } else {
            showAvatarPreview(Uri.parse(currentAvatarUrl));
        }

        Date birth = BirthTimeFormat.parse(user.getBirthTime());
        if (birth == null) {
            setBirth(null);
        } else {
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(birth);
            setBirth(calendar);
        }
    }

    private void showBirthPicker() {
        Calendar initial = birthCalendar != null ? (Calendar) birthCalendar.clone() : Calendar.getInstance();
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar picked = Calendar.getInstance();
            if (birthCalendar != null) {
                // 日期选择器只改年月日，保留原有的时分。
                picked.setTime(birthCalendar.getTime());
            }
            picked.set(Calendar.YEAR, year);
            picked.set(Calendar.MONTH, month);
            picked.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            setBirth(picked);
        },
                initial.get(Calendar.YEAR),
                initial.get(Calendar.MONTH),
                initial.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void setBirth(@Nullable Calendar calendar) {
        birthCalendar = calendar;
        if (calendar == null) {
            tvBirth.setText(R.string.birth_unset);
            tvBirth.setTextColor(getColor(R.color.hint_text));
            btnClearBirth.setVisibility(View.GONE);
        } else {
            tvBirth.setText(BirthTimeFormat.formatDisplay(calendar.getTime()));
            tvBirth.setTextColor(getColor(R.color.text_primary));
            btnClearBirth.setVisibility(View.VISIBLE);
        }
    }

    private void attemptSave() {
        if (!btnSave.isEnabled()) {
            return;
        }
        String name = etName.getText().toString().trim();
        String relation = etRelation.getText().toString().trim();
        String remark = etRemark.getText().toString().trim();

        etName.setError(null);
        etRelation.setError(null);
        etRemark.setError(null);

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
        if (relation.length() > 20) {
            etRelation.setError(getString(R.string.error_relation_too_long));
            etRelation.requestFocus();
            return;
        }
        if (remark.length() > 255) {
            etRemark.setError(getString(R.string.error_remark_too_long));
            etRemark.requestFocus();
            return;
        }
        int checkedGenderId = rgGender.getCheckedRadioButtonId();
        if (checkedGenderId != R.id.rb_male && checkedGenderId != R.id.rb_female) {
            Toast.makeText(this, R.string.error_gender_required, Toast.LENGTH_SHORT).show();
            return;
        }
        int gender = checkedGenderId == R.id.rb_male ? 1 : 2;

        String token = SessionManager.getToken(this);
        if (TextUtils.isEmpty(token)) {
            handleSessionExpired();
            return;
        }

        String avatar = avatarCleared ? null : currentAvatarUrl;
        UpdateUserRequest request = createRequest(name, gender, avatar, relation, remark);
        if (selectedAvatarUri != null) {
            uploadAvatar(token, name, gender, relation, remark, selectedAvatarUri);
        } else {
            save(token, request);
        }
    }

    private UpdateUserRequest createRequest(String name, int gender, String avatar,
                                            String relation, String remark) {
        return new UpdateUserRequest(
                name,
                gender,
                TextUtils.isEmpty(avatar) ? null : avatar,
                birthCalendar == null ? null : BirthTimeFormat.formatIso(birthCalendar.getTime()),
                TextUtils.isEmpty(relation) ? null : relation,
                TextUtils.isEmpty(remark) ? null : remark);
    }

    private void uploadAvatar(String token, String name, int gender,
                              String relation, String remark, Uri uri) {
        File compressed = null;
        try {
            compressed = compressAvatar(uri);
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, R.string.avatar_upload_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        setLoading(true);
        RequestBody body = RequestBody.create(MediaType.parse("image/jpeg"), compressed);
        MultipartBody.Part part = MultipartBody.Part.createFormData("file", "avatar.jpg", body);
        File uploadFile = compressed;
        uploadAvatarCall = ApiClient.getUserApi(this).uploadAvatar("Bearer " + token, part);
        uploadAvatarCall.enqueue(new Callback<ApiResponse<String>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<String>> call,
                                   @NonNull Response<ApiResponse<String>> response) {
                deleteQuietly(uploadFile);
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                ApiResponse<String> body = response.body();
                if (!response.isSuccessful() || body == null) {
                    setLoading(false);
                    Toast.makeText(EditProfileActivity.this,
                            R.string.avatar_upload_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (body.getCode() == 401) {
                    handleSessionExpired();
                    return;
                }
                if (!body.isSuccess() || TextUtils.isEmpty(body.getData())) {
                    setLoading(false);
                    Toast.makeText(EditProfileActivity.this,
                            TextUtils.isEmpty(body.getMessage())
                                    ? getString(R.string.avatar_upload_failed)
                                    : body.getMessage(), Toast.LENGTH_SHORT).show();
                    return;
                }
                save(token, createRequest(
                        name, gender, body.getData(), relation, remark));
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<String>> call, @NonNull Throwable t) {
                deleteQuietly(uploadFile);
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                setLoading(false);
                Toast.makeText(EditProfileActivity.this,
                        R.string.avatar_upload_failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void save(String token, UpdateUserRequest request) {
        if (uploadAvatarCall == null || !uploadAvatarCall.isExecuted()) {
            setLoading(true);
        }
        updateCall = ApiClient.getUserApi(this).updateMe("Bearer " + token, request);
        updateCall.enqueue(new Callback<ApiResponse<User>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<User>> call,
                                   @NonNull Response<ApiResponse<User>> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoading(false);

                ApiResponse<User> body = response.body();
                if (!response.isSuccessful() || body == null) {
                    Toast.makeText(EditProfileActivity.this,
                            getString(R.string.error_http, response.code()),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                if (body.getCode() == 401) {
                    handleSessionExpired();
                    return;
                }
                if (!body.isSuccess() || body.getData() == null) {
                    Toast.makeText(EditProfileActivity.this,
                            TextUtils.isEmpty(body.getMessage())
                                    ? getString(R.string.save_failed)
                                    : getString(R.string.save_failed_detail, body.getMessage()),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(EditProfileActivity.this,
                        R.string.save_success, Toast.LENGTH_SHORT).show();
                ProfileEvents.notifyChanged();
                Intent result = new Intent();
                result.putExtra(EXTRA_UPDATED_USER, body.getData());
                setResult(RESULT_OK, result);
                finish();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<User>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                setLoading(false);
                Toast.makeText(EditProfileActivity.this,
                        t instanceof IOException
                                ? getString(R.string.error_network)
                                : getString(R.string.save_failed),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        btnSave.setEnabled(!loading);
        btnSave.setText(loading ? R.string.saving : R.string.action_save);
    }

    /** token 失效：清理本地登录态并回到登录页。 */
    private void handleSessionExpired() {
        SessionManager.clear(this);
        PresenceManager.get().onLogout(this);
        Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        if (updateCall != null) {
            updateCall.cancel();
        }
        if (uploadAvatarCall != null) {
            uploadAvatarCall.cancel();
        }
        super.onDestroy();
    }

    private File compressAvatar(Uri uri) throws IOException {
        Bitmap bitmap;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new IOException("无法读取头像");
            }
            bitmap = BitmapFactory.decodeStream(input);
        }
        if (bitmap == null) {
            throw new IOException("头像格式不支持");
        }
        int maxSide = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (maxSide > 1024) {
            float scale = 1024f / maxSide;
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.round(bitmap.getWidth() * scale),
                    Math.round(bitmap.getHeight() * scale), true);
            if (scaled != bitmap) {
                bitmap.recycle();
            }
            bitmap = scaled;
        }
        File output = new File(getCacheDir(), "avatar_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)) {
                throw new IOException("头像压缩失败");
            }
        } finally {
            bitmap.recycle();
        }
        return output;
    }

    private void showAvatarPreview(Uri uri) {
        tvAvatarPlaceholder.setVisibility(View.GONE);
        ivAvatarPreview.setVisibility(View.VISIBLE);
        Glide.with(this).load(uri).centerCrop().into(ivAvatarPreview);
    }

    private void showAvatarPlaceholder(String name) {
        String value = name == null ? "" : name.trim();
        tvAvatarPlaceholder.setText(value.isEmpty() ? "" : value.substring(0, 1));
        tvAvatarPlaceholder.setVisibility(View.VISIBLE);
        ivAvatarPreview.setVisibility(View.GONE);
        Glide.with(this).clear(ivAvatarPreview);
    }

    private void deleteQuietly(File file) {
        if (file != null) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

}
