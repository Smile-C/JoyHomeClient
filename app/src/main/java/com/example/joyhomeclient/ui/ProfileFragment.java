package com.example.joyhomeclient.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.joyhomeclient.MainActivity;
import com.example.joyhomeclient.R;
import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.network.ApiClient;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 我的页：展示当前账号资料并提供退出登录入口。 */
public class ProfileFragment extends Fragment {

    private static final String TAG = "ProfileFragment";
    /** 底部悬浮导航栏（68dp + 20dp 悬浮间距 + 余量）占用的内容高度。 */
    private static final float NAV_CLEARANCE_DP = 104f;

    private View currentUserCard;
    private TextView tvCurrentAvatar;
    private TextView tvCurrentName;
    private TextView tvCurrentRelation;
    private TextView tvCurrentGender;
    private TextView tvProfileStatus;
    private TextView tvInfoPhone;
    private TextView tvInfoGender;
    private TextView tvInfoBirth;
    private TextView tvInfoRemark;

    private Call<ApiResponse<User>> currentUserCall;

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
        loadCurrentUser();
    }

    @Override
    public void onDestroyView() {
        if (currentUserCall != null) {
            currentUserCall.cancel();
            currentUserCall = null;
        }
        super.onDestroyView();
    }

    private void bindViews(@NonNull View view) {
        currentUserCard = view.findViewById(R.id.current_user_card);
        tvCurrentAvatar = view.findViewById(R.id.tv_current_avatar);
        tvCurrentName = view.findViewById(R.id.tv_current_name);
        tvCurrentRelation = view.findViewById(R.id.tv_current_relation);
        tvCurrentGender = view.findViewById(R.id.tv_current_gender);
        tvProfileStatus = view.findViewById(R.id.tv_profile_status);
        tvInfoPhone = view.findViewById(R.id.tv_info_phone);
        tvInfoGender = view.findViewById(R.id.tv_info_gender);
        tvInfoBirth = view.findViewById(R.id.tv_info_birth);
        tvInfoRemark = view.findViewById(R.id.tv_info_remark);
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
        tvCurrentAvatar.setText(R.string.logo_text);
        tvCurrentAvatar.setBackgroundTintList(ColorStateList.valueOf(
                requireContext().getColor(R.color.avatar_default)));
        tvCurrentName.setText(R.string.current_user_placeholder);
        tvCurrentRelation.setVisibility(View.GONE);
        tvCurrentGender.setVisibility(View.GONE);
        tvProfileStatus.setText(R.string.current_user_loading);
        tvProfileStatus.setVisibility(View.VISIBLE);
        resetInfoValues();
    }

    private void bindCurrentUser(User user) {
        if (getContext() == null) {
            return;
        }
        String name = TextUtils.isEmpty(user.getName())
                ? getString(R.string.user_unnamed)
                : user.getName();
        tvCurrentAvatar.setText(name.substring(0, 1));
        tvCurrentName.setText(name);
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
        tvCurrentAvatar.setBackgroundTintList(
                ColorStateList.valueOf(requireContext().getColor(colorRes)));

        String empty = getString(R.string.profile_value_empty);
        tvInfoPhone.setText(TextUtils.isEmpty(user.getPhone())
                ? empty
                : user.getPhone());
        tvInfoGender.setText(genderText(user.getGender()));
        tvInfoBirth.setText(TextUtils.isEmpty(user.getBirthTime())
                ? empty
                : formatBirth(user.getBirthTime()));
        tvInfoRemark.setText(TextUtils.isEmpty(user.getRemark())
                ? empty
                : user.getRemark());
        currentUserCard.setVisibility(View.VISIBLE);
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

    private static String formatBirth(String birthTime) {
        SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.CHINA);
        parser.setLenient(false);
        try {
            Date date = parser.parse(birthTime);
            if (date != null) {
                return new SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(date);
            }
        } catch (ParseException ignored) {
            // 解析失败时退化为原始字符串
        }
        return birthTime.length() >= 10 ? birthTime.substring(0, 10) : birthTime;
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
