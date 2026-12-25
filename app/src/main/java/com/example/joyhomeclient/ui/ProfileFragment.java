package com.example.joyhomeclient.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.IntentCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.joyhomeclient.EditProfileActivity;
import com.example.joyhomeclient.MainActivity;
import com.example.joyhomeclient.R;
import com.example.joyhomeclient.data.PresenceManager;
import com.example.joyhomeclient.data.ProfileCache;
import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.IpLocation;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.network.ApiClient;
import com.example.joyhomeclient.util.AvatarBinder;
import com.example.joyhomeclient.util.BirthTimeFormat;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.util.Collections;
import java.util.Set;

/** 我的页：展示当前账号资料，提供编辑资料与退出登录入口。 */
public class ProfileFragment extends Fragment implements PresenceManager.Listener {

    private static final String TAG = "ProfileFragment";
    /** 底部悬浮导航栏（68dp + 20dp 悬浮间距 + 余量）占用的内容高度。 */
    private static final float NAV_CLEARANCE_DP = 104f;

    private View currentUserCard;
    private TextView tvCurrentAvatar;
    private ImageView ivCurrentAvatar;
    private TextView tvCurrentName;
    private TextView tvCurrentRelation;
    private TextView tvCurrentGender;
    private TextView tvProfileStatus;
    private TextView tvInfoPhone;
    private TextView tvInfoGender;
    private TextView tvInfoBirth;
    private TextView tvInfoRemark;
    private TextView tvInfoIpLocation;
    private TextView btnEditProfile;
    private View currentUserPresenceDot;

    private Call<ApiResponse<User>> currentUserCall;
    private Call<ApiResponse<IpLocation>> ipLocationCall;

    /** 已加载成功的当前用户；为 null 时不允许进入编辑页。 */
    @Nullable
    private User currentUser;

    private Set<Long> onlineUserIds = Collections.emptySet();

    private final ActivityResultLauncher<Intent> editProfileLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                // 先展示编辑页返回的资料，再从服务端确认最终保存结果。
                User updated = IntentCompat.getSerializableExtra(result.getData(),
                        EditProfileActivity.EXTRA_UPDATED_USER, User.class);
                if (updated != null && getContext() != null) {
                    ProfileCache.save(requireContext(), updated);
                    bindCurrentUser(updated);
                    // 再从服务端读取一次，确保页面展示的是数据库最终保存的头像地址。
                    loadCurrentUser();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindViews(view);
        applyInsets(view);
        showCurrentUserPlaceholder();
        User cachedUser = ProfileCache.load(requireContext());
        if (cachedUser != null) {
            bindCurrentUser(cachedUser);
            tvProfileStatus.setText(R.string.current_user_syncing);
            tvProfileStatus.setVisibility(View.VISIBLE);
        }
        loadCurrentUser();
        loadIpLocation();
    }

    @Override
    public void onStart() {
        super.onStart();
        PresenceManager.get().setListener(this);
    }

    @Override
    public void onStop() {
        PresenceManager.get().clearListener(this);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (currentUserCall != null) {
            currentUserCall.cancel();
            currentUserCall = null;
        }
        if (ipLocationCall != null) {
            ipLocationCall.cancel();
            ipLocationCall = null;
        }
        super.onDestroyView();
    }

    private void bindViews(@NonNull View view) {
        currentUserCard = view.findViewById(R.id.current_user_card);
        tvCurrentAvatar = view.findViewById(R.id.tv_current_avatar);
        ivCurrentAvatar = view.findViewById(R.id.iv_current_avatar);
        tvCurrentName = view.findViewById(R.id.tv_current_name);
        tvCurrentRelation = view.findViewById(R.id.tv_current_relation);
        tvCurrentGender = view.findViewById(R.id.tv_current_gender);
        tvProfileStatus = view.findViewById(R.id.tv_profile_status);
        tvInfoPhone = view.findViewById(R.id.tv_info_phone);
        tvInfoGender = view.findViewById(R.id.tv_info_gender);
        tvInfoBirth = view.findViewById(R.id.tv_info_birth);
        tvInfoRemark = view.findViewById(R.id.tv_info_remark);
        tvInfoIpLocation = view.findViewById(R.id.tv_info_ip_location);
        btnEditProfile = view.findViewById(R.id.btn_edit_profile);
        currentUserPresenceDot = view.findViewById(R.id.view_current_presence_dot);
        btnEditProfile.setOnClickListener(v -> openEditProfile());
        view.findViewById(R.id.tv_logout).setOnClickListener(v -> {
            MainActivity host = mainActivity();
            if (host != null) {
                host.confirmLogout();
            }
        });
    }

    /** 顶部让出状态栏给蓝色头部背景，滚动内容底部为悬浮导航栏留出空间。 */
    private void applyInsets(@NonNull View root) {
        final View header = root.findViewById(R.id.header);
        final View content = root.findViewById(R.id.profile_content);
        final int headerPaddingTop = header.getPaddingTop();
        final int contentPaddingBottom = content.getPaddingBottom();
        final int navClearance = Math.round(
                NAV_CLEARANCE_DP * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            header.setPadding(
                    header.getPaddingLeft(),
                    headerPaddingTop + bars.top,
                    header.getPaddingRight(),
                    header.getPaddingBottom());
            content.setPadding(
                    content.getPaddingLeft(),
                    content.getPaddingTop(),
                    content.getPaddingRight(),
                    contentPaddingBottom + bars.bottom + navClearance);
            return windowInsets;
        });
    }

    private void openEditProfile() {
        if (currentUser == null) {
            // 资料还没加载成功，此时编辑会覆盖掉服务端已有数据，直接拦下。
            Toast.makeText(requireContext(), R.string.edit_profile_load_failed,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(requireContext(), EditProfileActivity.class);
        intent.putExtra(EditProfileActivity.EXTRA_USER, currentUser);
        editProfileLauncher.launch(intent);
    }

    private void loadCurrentUser() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        String token = SessionManager.getToken(requireContext());
        if (TextUtils.isEmpty(token)) {
            MainActivity host = mainActivity();
            if (host != null) {
                host.goToLogin();
            }
            return;
        }
        currentUserCall = ApiClient.getAuthApi(requireContext()).getCurrentUser("Bearer " + token);
        currentUserCall.enqueue(new Callback<ApiResponse<User>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<User>> call,
                                   @NonNull Response<ApiResponse<User>> response) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                ApiResponse<User> body = response.body();
                if (!response.isSuccessful() || body == null) {
                    showCurrentUserError(getString(R.string.error_current_user));
                    return;
                }
                if (body.getCode() == 401) {
                    MainActivity host = mainActivity();
                    if (host != null) {
                        host.handleSessionExpired();
                    }
                    return;
                }
                if (!body.isSuccess() || body.getData() == null) {
                    showCurrentUserError(TextUtils.isEmpty(body.getMessage())
                            ? getString(R.string.error_current_user)
                            : getString(R.string.error_current_user_detail, body.getMessage()));
                    return;
                }
                ProfileCache.save(requireContext(), body.getData());
                bindCurrentUser(body.getData());
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<User>> call,
                                  @NonNull Throwable t) {
                if (!isAdded() || getView() == null || call.isCanceled()) {
                    return;
                }
                Log.e(TAG, "loadCurrentUser failed", t);
                showCurrentUserError(getString(R.string.error_current_user));
            }
        });
    }

    /** 先展示占位信息，保证接口失败时仍能使用退出登录 / 切换服务器。 */
    private void showCurrentUserPlaceholder() {
        if (getContext() == null) {
            return;
        }
        currentUser = null;
        currentUserPresenceDot.setVisibility(View.GONE);
        btnEditProfile.setEnabled(false);
        btnEditProfile.setAlpha(0.5f);
        tvCurrentAvatar.setText("");
        tvCurrentAvatar.setVisibility(View.GONE);
        tvCurrentAvatar.setBackgroundTintList(ColorStateList.valueOf(
                requireContext().getColor(R.color.avatar_default)));
        if (ivCurrentAvatar != null) {
            ivCurrentAvatar.setVisibility(View.GONE);
        }
        tvCurrentName.setText(R.string.current_user_placeholder);
        tvCurrentRelation.setVisibility(View.GONE);
        tvCurrentGender.setVisibility(View.GONE);
        tvProfileStatus.setText(R.string.current_user_loading);
        tvProfileStatus.setVisibility(View.VISIBLE);
        resetInfoValues();
        tvInfoIpLocation.setText(R.string.profile_value_placeholder);
    }

    private void loadIpLocation() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        String token = SessionManager.getToken(requireContext());
        if (TextUtils.isEmpty(token)) {
            return;
        }
        ipLocationCall = ApiClient.getAuthApi(requireContext())
                .getIpLocation("Bearer " + token);
        ipLocationCall.enqueue(new Callback<ApiResponse<IpLocation>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<IpLocation>> call,
                                   @NonNull Response<ApiResponse<IpLocation>> response) {
                if (!isAdded() || getView() == null || call.isCanceled()) {
                    return;
                }
                ApiResponse<IpLocation> body = response.body();
                if (body != null && body.getCode() == 401) {
                    MainActivity host = mainActivity();
                    if (host != null) {
                        host.handleSessionExpired();
                    }
                    return;
                }
                if (response.isSuccessful() && body != null && body.isSuccess()
                        && body.getData() != null) {
                    String location = body.getData().getDisplayName();
                    tvInfoIpLocation.setText(TextUtils.isEmpty(location)
                            ? getString(R.string.profile_value_empty) : location);
                } else {
                    tvInfoIpLocation.setText(R.string.profile_value_empty);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<IpLocation>> call,
                                  @NonNull Throwable t) {
                if (!isAdded() || getView() == null || call.isCanceled()) {
                    return;
                }
                tvInfoIpLocation.setText(R.string.profile_value_empty);
            }
        });
    }

    private void bindCurrentUser(User user) {
        if (getContext() == null) {
            return;
        }
        currentUser = user;
        updateCurrentUserOnlineDot();
        btnEditProfile.setEnabled(true);
        btnEditProfile.setAlpha(1f);

        String rawName = user.getName() == null ? "" : user.getName().trim();
        String name = TextUtils.isEmpty(rawName)
                ? getString(R.string.user_unnamed)
                : rawName;
        tvCurrentName.setText(name);
        // 没有头像时显示姓名首字，找不到姓名时保留性别对应的纯色背景。
        AvatarBinder.bind(tvCurrentAvatar, ivCurrentAvatar, rawName, user.getAvatar(), true);

        tvCurrentRelation.setVisibility(View.VISIBLE);
        tvCurrentRelation.setText(TextUtils.isEmpty(user.getRelation())
                ? getString(R.string.user_default_relation)
                : user.getRelation());
        tvCurrentGender.setVisibility(View.VISIBLE);
        tvCurrentGender.setText(genderText(user.getGender()));
        tvProfileStatus.setVisibility(View.GONE);

        int colorRes;
        if (user.getGender() == 1) {
            colorRes = R.color.avatar_blue;
        } else if (user.getGender() == 2) {
            colorRes = R.color.avatar_pink;
        } else {
            colorRes = R.color.avatar_default;
        }
        ColorStateList avatarColor = ColorStateList.valueOf(
                requireContext().getColor(colorRes));
        tvCurrentAvatar.setBackgroundTintList(avatarColor);
        ivCurrentAvatar.setBackgroundTintList(avatarColor);

        String empty = getString(R.string.profile_value_empty);
        tvInfoPhone.setText(TextUtils.isEmpty(user.getPhone())
                ? empty
                : user.getPhone());
        tvInfoGender.setText(genderText(user.getGender()));
        tvInfoBirth.setText(TextUtils.isEmpty(user.getBirthTime())
                ? empty
                : BirthTimeFormat.formatDisplay(user.getBirthTime()));
        tvInfoRemark.setText(TextUtils.isEmpty(user.getRemark())
                ? empty
                : user.getRemark());
        currentUserCard.setVisibility(View.VISIBLE);
    }

    @Override
    public void onPresenceChanged(@NonNull Set<Long> onlineUserIds) {
        this.onlineUserIds = onlineUserIds;
        updateCurrentUserOnlineDot();
    }

    @Override
    public void onUnauthorized() {
        MainActivity host = mainActivity();
        if (host != null) {
            host.handleSessionExpired();
        }
    }

    private void updateCurrentUserOnlineDot() {
        if (currentUserPresenceDot == null || currentUser == null) {
            return;
        }
        currentUserPresenceDot.setVisibility(
                onlineUserIds.contains(currentUser.getId()) ? View.VISIBLE : View.GONE);
    }

    private void resetInfoValues() {
        String placeholder = getString(R.string.profile_value_placeholder);
        tvInfoPhone.setText(placeholder);
        tvInfoGender.setText(placeholder);
        tvInfoBirth.setText(placeholder);
        tvInfoRemark.setText(placeholder);
    }

    private String genderText(int gender) {
        if (gender == 1) {
            return getString(R.string.gender_male);
        }
        if (gender == 2) {
            return getString(R.string.gender_female);
        }
        return getString(R.string.gender_unknown);
    }

    private void showCurrentUserError(String message) {
        tvProfileStatus.setText(R.string.current_user_failed);
        tvProfileStatus.setVisibility(View.VISIBLE);
        if (getContext() != null) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
        }
    }

    @Nullable
    private MainActivity mainActivity() {
        Activity activity = getActivity();
        return activity instanceof MainActivity ? (MainActivity) activity : null;
    }
}
