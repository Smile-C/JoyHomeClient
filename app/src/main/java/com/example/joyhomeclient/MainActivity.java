package com.example.joyhomeclient;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.example.joyhomeclient.data.PresenceManager;
import com.example.joyhomeclient.data.SessionManager;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.network.ApiClient;
import com.example.joyhomeclient.ui.FamilyFragment;
import com.example.joyhomeclient.ui.GlassNavigationBar;
import com.example.joyhomeclient.ui.LedgerFragment;
import com.example.joyhomeclient.ui.GenealogyFragment;
import com.example.joyhomeclient.ui.ProfileFragment;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * 单 Activity 宿主：在家庭、记账、族谱、我的四个 Fragment 间切换，
 * 底部为带液态玻璃胶囊指示器的悬浮导航栏。
 */
public class MainActivity extends FragmentActivity {

    private static final String TAG = "MainActivity";
    private static final String KEY_SELECTED_TAB = "selected_tab";
    private static final int TAB_COUNT = 4;

    private ViewPager2 pager;
    private GlassNavigationBar bottomNav;
    private View bottomNavShell;
    private ImageView iconFamily;
    private ImageView iconLedger;
    private ImageView iconGenealogy;
    private ImageView iconProfile;
    private TextView labelFamily;
    private TextView labelLedger;
    private TextView labelGenealogy;
    private TextView labelProfile;

    private int selectedPage;
    private Call<ApiResponse<Void>> logoutCall;
    private AlertDialog logoutProgressDialog;
    private boolean logoutInProgress;
    private boolean sessionExpiredHandled;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!SessionManager.isLoggedIn(this)) {
            goToLogin();
            return;
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        boolean nightMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        // 顶部蓝色头部始终使用浅色图标；底部导航区域随昼夜切换图标明暗。
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(!nightMode);
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            selectedPage = savedInstanceState.getInt(KEY_SELECTED_TAB, 0);
        }

        bindViews();
        applyNavInsets();
        setupPager();
        setupNav();
        updateNavColors();
        bottomNav.post(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            pager.setCurrentItem(selectedPage, false);
            bottomNav.setSelectedPage(selectedPage, false);
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_SELECTED_TAB, selectedPage);
    }

    private void bindViews() {
        pager = findViewById(R.id.pager);
        bottomNav = findViewById(R.id.bottom_nav);
        bottomNavShell = findViewById(R.id.bottom_nav_shell);
        iconFamily = findViewById(R.id.icon_family);
        iconLedger = findViewById(R.id.icon_ledger);
        iconGenealogy = findViewById(R.id.icon_genealogy);
        iconProfile = findViewById(R.id.icon_profile);
        labelFamily = findViewById(R.id.label_family);
        labelLedger = findViewById(R.id.label_ledger);
        labelGenealogy = findViewById(R.id.label_genealogy);
        labelProfile = findViewById(R.id.label_profile);
    }

    /** 悬浮导航栏底部让出系统手势条高度，保持基础 20dp 悬浮间距。 */
    private void applyNavInsets() {
        final int baseMarginBottom =
                ((ViewGroup.MarginLayoutParams) bottomNavShell.getLayoutParams()).bottomMargin;
        ViewCompat.setOnApplyWindowInsetsListener(bottomNavShell, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            ViewGroup.MarginLayoutParams params =
                    (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            int targetMargin = baseMarginBottom + bars.bottom;
            if (params.bottomMargin != targetMargin) {
                params.bottomMargin = targetMargin;
                view.setLayoutParams(params);
            }
            return windowInsets;
        });
    }

    private void setupPager() {
        pager.setAdapter(new MainPagerAdapter(this));
        // 首屏只保留相邻页面，避免首次登录时同时请求家庭、族谱和个人中心。
        pager.setOffscreenPageLimit(1);
        pager.setUserInputEnabled(false);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageScrolled(int position, float positionOffset,
                                       int positionOffsetPixels) {
                if (positionOffset > 0f) {
                    bottomNav.setScrollProgress(position + positionOffset);
                }
            }

            @Override
            public void onPageSelected(int position) {
                selectedPage = position;
                updateNavColors();
            }
        });
    }

    private void setupNav() {
        findViewById(R.id.nav_family).setOnClickListener(v -> selectTabFromTap(0));
        findViewById(R.id.nav_ledger).setOnClickListener(v -> selectTabFromTap(1));
        findViewById(R.id.nav_genealogy).setOnClickListener(v -> selectTabFromTap(2));
        findViewById(R.id.nav_profile).setOnClickListener(v -> selectTabFromTap(3));
        bottomNav.setOnTabDragListener(page -> showTab(page, true));
    }

    private void selectTabFromTap(int page) {
        if (page != selectedPage) {
            bottomNav.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        showTab(page, true);
    }

    private void showTab(int page, boolean animateIndicator) {
        boolean changed = selectedPage != page;
        selectedPage = page;
        if (changed) {
            pager.setCurrentItem(page, false);
        }
        bottomNav.setSelectedPage(page, animateIndicator);
        updateNavColors();
    }

    private void updateNavColors() {
        int selectedColor = getColor(R.color.nav_selected);
        int unselectedColor = getColor(R.color.nav_unselected);
        int[] colors = {unselectedColor, unselectedColor, unselectedColor, unselectedColor};
        colors[selectedPage] = selectedColor;

        iconFamily.setImageTintList(ColorStateList.valueOf(colors[0]));
        labelFamily.setTextColor(colors[0]);
        iconLedger.setImageTintList(ColorStateList.valueOf(colors[1]));
        labelLedger.setTextColor(colors[1]);
        iconGenealogy.setImageTintList(ColorStateList.valueOf(colors[2]));
        labelGenealogy.setTextColor(colors[2]);
        iconProfile.setImageTintList(ColorStateList.valueOf(colors[3]));
        labelProfile.setTextColor(colors[3]);
    }

    /** “我的”页退出按钮调用：先确认，再通知服务端使 token 失效。 */
    public void confirmLogout() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.logout_confirm, (dialog, which) -> performLogout())
                .show();
    }

    /** 先通知服务端让 token 失效，无论成功与否都清理本地登录态并回到登录页。 */
    private void performLogout() {
        if (logoutInProgress) {
            return;
        }
        String token = SessionManager.getToken(this);
        if (TextUtils.isEmpty(token)) {
            SessionManager.clear(this);
            goToLogin();
            return;
        }

        logoutInProgress = true;
        showLogoutProgress();
        logoutCall = ApiClient.getAuthApi(this).logout("Bearer " + token);
        logoutCall.enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                   @NonNull Response<ApiResponse<Void>> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                ApiResponse<Void> body = response.body();
                if (!response.isSuccessful() || body == null || !body.isSuccess()) {
                    Log.w(TAG, "logout rejected: HTTP " + response.code()
                            + ", code=" + (body == null ? "-" : body.getCode()));
                }
                completeLogout();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<Void>> call,
                                  @NonNull Throwable t) {
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                Log.w(TAG, "logout request failed", t);
                completeLogout();
            }
        });
    }

    private void showLogoutProgress() {
        if (logoutProgressDialog == null) {
            View content = getLayoutInflater().inflate(R.layout.dialog_progress, null);
            logoutProgressDialog = new AlertDialog.Builder(this)
                    .setView(content)
                    .setCancelable(false)
                    .create();
        }
        logoutProgressDialog.show();
    }

    private void dismissLogoutProgress() {
        if (logoutProgressDialog != null && logoutProgressDialog.isShowing()) {
            logoutProgressDialog.dismiss();
        }
    }

    private void completeLogout() {
        logoutInProgress = false;
        PresenceManager.get().onLogout(this);
        SessionManager.clear(this);
        dismissLogoutProgress();
        goToLogin();
    }

    /** token 失效统一处理：清理会话并回到登录页，多个接口同时 401 时只执行一次。 */
    public void handleSessionExpired() {
        if (sessionExpiredHandled || logoutInProgress || isFinishing() || isDestroyed()) {
            return;
        }
        sessionExpiredHandled = true;
        SessionManager.clear(this);
        PresenceManager.get().onLogout(this);
        Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
        goToLogin();
    }

    public void goToLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        dismissLogoutProgress();
        if (logoutInProgress) {
            // 退出请求进行中页面被销毁（如旋转）：本地登录态必须清除。
            SessionManager.clear(this);
        }
        if (logoutCall != null) {
            logoutCall.cancel();
        }
        super.onDestroy();
    }

    private static class MainPagerAdapter extends FragmentStateAdapter {

        MainPagerAdapter(MainActivity activity) {
            super(activity);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            if (position == 0) {
                return new FamilyFragment();
            }
            if (position == 1) {
                return new LedgerFragment();
            }
            if (position == 2) {
                return new GenealogyFragment();
            }
            return new ProfileFragment();
        }

        @Override
        public int getItemCount() {
            return TAB_COUNT;
        }
    }
}
