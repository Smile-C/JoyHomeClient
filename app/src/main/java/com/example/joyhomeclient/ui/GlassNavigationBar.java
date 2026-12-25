package com.example.joyhomeclient.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.joyhomeclient.R;

/**
 * 四页点击 / 拖动式液态玻璃导航栏，胶囊指示器按页面索引定位。
 *
 * <p>拖动时胶囊跟随手指移动并放大，经过相邻标签时触发轻微触觉反馈；
 * 松手后回弹到目标标签并恢复原始尺寸。</p>
 */
public class GlassNavigationBar extends FrameLayout {

    public interface OnTabDragListener {
        void onTabSelectedByDrag(int page);
    }

    private static final int TAB_COUNT = 4;
    private static final int[] TAB_IDS = {
            R.id.nav_family,
            R.id.nav_ledger,
            R.id.nav_genealogy,
            R.id.nav_profile
    };
    private static final float DRAG_SCALE = 1.40f;
    private static final long SCALE_TRANSITION_MS = 230L;

    private final int touchSlop;
    private final PathInterpolator scaleInterpolator =
            new PathInterpolator(0.2f, 0f, 0f, 1f);
    private final PathInterpolator slideInterpolator =
            new PathInterpolator(0.2f, 0.8f, 0.2f, 1f);

    private int selectedPage;
    private View indicator;
    private OnTabDragListener dragListener;
    private float downX;
    private float downY;
    private float dragStartProgress;
    private float dragProgress;
    private int lastHapticPage;
    private boolean dragging;

    public GlassNavigationBar(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setClipChildren(false);
        setClipToPadding(false);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public void setOnTabDragListener(@Nullable OnTabDragListener listener) {
        dragListener = listener;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                dragStartProgress = selectedPage;
                dragProgress = selectedPage;
                lastHapticPage = selectedPage;
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    animateIndicatorScale(DRAG_SCALE, DRAG_SCALE);
                    return true;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    float tabWidth = Math.max(1f,
                            (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) TAB_COUNT);
                    dragProgress = clamp(dragStartProgress - (downX - event.getX()) / tabWidth,
                            0f, TAB_COUNT - 1);
                    setScrollProgress(dragProgress);
                    int hoveredPage = Math.round(dragProgress);
                    if (hoveredPage != lastHapticPage) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        lastHapticPage = hoveredPage;
                    }
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    int targetPage = Math.max(0,
                            Math.min(TAB_COUNT - 1, Math.round(dragProgress)));
                    if (dragListener != null) {
                        dragListener.onTabSelectedByDrag(targetPage);
                    } else {
                        setSelectedPage(targetPage, true);
                    }
                    performClick();
                    return true;
                }
                return false;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    setSelectedPage(selectedPage, true);
                    return true;
                }
                return false;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    /** 将胶囊指示器对齐到指定页面；animate=true 时带平移与缩放回弹动画。 */
    public void setSelectedPage(int page, boolean animate) {
        selectedPage = clampPage(page);
        if (indicator == null) {
            indicator = findViewWithTag("glass_nav_indicator");
        }
        View tab = selectedTab();
        if (indicator == null || getWidth() == 0 || tab == null || tab.getWidth() == 0) {
            return;
        }
        float target = indicatorTranslationFor(tab);
        updateIndicatorSize(tab);
        if (animate) {
            indicator.animate().cancel();
            indicator.animate()
                    .translationX(target)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(360L)
                    .setInterpolator(slideInterpolator)
                    .start();
        } else {
            indicator.animate().cancel();
            indicator.setTranslationX(target);
            indicator.setScaleX(1f);
            indicator.setScaleY(1f);
        }
    }

    /** 跟随 ViewPager 的实时滚动进度移动，页面索引为 0–3。 */
    public void setScrollProgress(float progress) {
        if (indicator == null) {
            indicator = findViewWithTag("glass_nav_indicator");
        }
        if (indicator == null || getWidth() == 0) {
            return;
        }
        float bounded = clamp(progress, 0f, TAB_COUNT - 1);
        int page = Math.min(TAB_COUNT - 1, (int) Math.floor(bounded));
        float fraction = bounded - page;
        View startTab = tabAt(page);
        View endTab = tabAt(Math.min(TAB_COUNT - 1, page + 1));
        if (startTab == null || endTab == null || startTab.getWidth() == 0) {
            return;
        }
        float start = indicatorTranslationFor(startTab);
        float end = indicatorTranslationFor(endTab);
        int width = Math.round(startTab.getWidth()
                + (endTab.getWidth() - startTab.getWidth()) * fraction);
        ViewGroup.LayoutParams params = indicator.getLayoutParams();
        if (params.width != width) {
            params.width = width;
            indicator.setLayoutParams(params);
        }
        indicator.setTranslationX(start + (end - start) * fraction);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (indicator == null) {
            indicator = findViewWithTag("glass_nav_indicator");
        }
        alignIndicator();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        indicator = findViewWithTag("glass_nav_indicator");
    }

    private void animateIndicatorScale(float scaleX, float scaleY) {
        if (indicator == null) {
            indicator = findViewWithTag("glass_nav_indicator");
        }
        if (indicator == null) {
            return;
        }
        indicator.animate().cancel();
        indicator.animate()
                .scaleX(scaleX)
                .scaleY(scaleY)
                .setDuration(SCALE_TRANSITION_MS)
                .setInterpolator(scaleInterpolator)
                .start();
    }

    private void alignIndicator() {
        View tab = selectedTab();
        if (indicator == null || tab == null || tab.getWidth() == 0) {
            return;
        }
        updateIndicatorSize(tab);
        indicator.setTranslationX(indicatorTranslationFor(tab));
    }

    private void updateIndicatorSize(View tab) {
        ViewGroup.LayoutParams params = indicator.getLayoutParams();
        int targetWidth = tab.getWidth();
        int targetHeight = getHeight() - getPaddingTop() - getPaddingBottom();
        if (params.width != targetWidth || params.height != targetHeight) {
            params.width = targetWidth;
            params.height = targetHeight;
            indicator.setLayoutParams(params);
        }
    }

    private float indicatorTranslationFor(View tab) {
        int[] navLocation = new int[2];
        int[] tabLocation = new int[2];
        getLocationOnScreen(navLocation);
        tab.getLocationOnScreen(tabLocation);
        return tabLocation[0] - navLocation[0] - indicator.getLeft();
    }

    @Nullable
    private View selectedTab() {
        return tabAt(selectedPage);
    }

    @Nullable
    private View tabAt(int page) {
        return findViewById(TAB_IDS[clampPage(page)]);
    }

    private static int clampPage(int page) {
        return Math.max(0, Math.min(TAB_COUNT - 1, page));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
