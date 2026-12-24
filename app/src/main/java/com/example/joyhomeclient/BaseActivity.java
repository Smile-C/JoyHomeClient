package com.example.joyhomeclient;

import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.activity.ComponentActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * 页面基类：内容延伸到系统栏后面，系统栏图标随机应用昼夜模式切换明暗。
 */
public abstract class BaseActivity extends ComponentActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);

        boolean nightMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!nightMode);
        controller.setAppearanceLightNavigationBars(!nightMode);
    }

    /** 给内容根布局补充系统栏与键盘的 inset 内边距。 */
    protected void applyInsets(View content) {
        final int basePaddingTop = content.getPaddingTop();
        final int basePaddingBottom = content.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(
                    view.getPaddingLeft(),
                    basePaddingTop + bars.top,
                    view.getPaddingRight(),
                    basePaddingBottom + Math.max(bars.bottom, ime.bottom));
            return windowInsets;
        });
    }

    protected boolean isValidPhone(String phone) {
        return phone != null && phone.matches("1\\d{10}");
    }
}
