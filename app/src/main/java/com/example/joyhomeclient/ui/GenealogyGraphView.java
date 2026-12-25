package com.example.joyhomeclient.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.joyhomeclient.R;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 族谱关系图画布。成员按辈分分层，节点由 Fragment 创建，关系线由本 View 绘制。
 */
public class GenealogyGraphView extends ViewGroup {

    private static final int CANVAS_MIN_WIDTH_DP = 320;
    private static final int HORIZONTAL_GAP_DP = 30;
    private static final int VERTICAL_GAP_DP = 86;
    private static final int HORIZONTAL_PADDING_DP = 28;
    private static final int VERTICAL_PADDING_DP = 30;

    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path edgePath = new Path();
    private final Map<Long, View> nodeViews = new HashMap<>();
    private final List<Edge> edges = new ArrayList<>();
    private final Map<Integer, List<View>> rows = new TreeMap<>();
    private final int horizontalGap;
    private final int verticalGap;
    private final int horizontalPadding;
    private final int verticalPadding;
    private String emptyMessage;

    public GenealogyGraphView(@NonNull Context context) {
        this(context, null);
    }

    public GenealogyGraphView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setClipChildren(false);
        horizontalGap = dp(HORIZONTAL_GAP_DP);
        verticalGap = dp(VERTICAL_GAP_DP);
        horizontalPadding = dp(HORIZONTAL_PADDING_DP);
        verticalPadding = dp(VERTICAL_PADDING_DP);
        edgePaint.setColor(0xFFE8EFF7);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(3));
        edgePaint.setStrokeCap(Paint.Cap.SQUARE);
        edgePaint.setStrokeJoin(Paint.Join.MITER);
    }

    public static final class Node {
        public final long userId;
        public final int level;
        public final View view;

        public Node(long userId, int level, @NonNull View view) {
            this.userId = userId;
            this.level = level;
            this.view = view;
        }
    }

    public static final class Edge {
        public final long fromUserId;
        public final long toUserId;
        @Nullable public final String relationCode;

        public Edge(long fromUserId, long toUserId, @Nullable String relationCode) {
            this.fromUserId = fromUserId;
            this.toUserId = toUserId;
            this.relationCode = relationCode;
        }
    }

    public void setEmptyMessage(@Nullable String message) {
        emptyMessage = message;
    }

    public void setGraph(@NonNull List<Node> nodes, @Nullable List<Edge> graphEdges) {
        removeAllViews();
        nodeViews.clear();
        edges.clear();
        rows.clear();

        if (nodes.isEmpty()) {
            addEmptyView();
            requestLayout();
            invalidate();
            return;
        }

        for (Node node : nodes) {
            if (node.view == null || nodeViews.containsKey(node.userId)) continue;
            nodeViews.put(node.userId, node.view);
            rows.computeIfAbsent(node.level, ignored -> new ArrayList<>()).add(node.view);
            addView(node.view);
        }

        // 一对成员通常会有正向和反向两条记录，关系图只画一条连接线。
        Set<String> seenPairs = new HashSet<>();
        if (graphEdges != null) {
            for (Edge edge : graphEdges) {
                if (!nodeViews.containsKey(edge.fromUserId)
                        || !nodeViews.containsKey(edge.toUserId)
                        || edge.fromUserId == edge.toUserId) {
                    continue;
                }
                long low = Math.min(edge.fromUserId, edge.toUserId);
                long high = Math.max(edge.fromUserId, edge.toUserId);
                if (seenPairs.add(low + ":" + high)) edges.add(edge);
            }
        }
        requestLayout();
        invalidate();
    }

    private void addEmptyView() {
        TextView empty = new TextView(getContext());
        empty.setText(TextUtils.isEmpty(emptyMessage) ? getContext().getString(R.string.empty_members)
                : emptyMessage);
        empty.setTextColor(getContext().getColor(R.color.text_secondary));
        empty.setTextSize(14);
        empty.setGravity(android.view.Gravity.CENTER);
        empty.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        empty.setPadding(0, dp(28), 0, dp(28));
        addView(empty, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxRowWidth = 0;
        int contentHeight = verticalPadding * 2;
        for (List<View> row : rows.values()) {
            int rowWidth = 0;
            int rowHeight = 0;
            for (View child : row) {
                measureChild(child, widthMeasureSpec, heightMeasureSpec);
                rowWidth += child.getMeasuredWidth();
                rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
            }
            if (!row.isEmpty()) rowWidth += horizontalGap * (row.size() - 1);
            maxRowWidth = Math.max(maxRowWidth, rowWidth);
            contentHeight += rowHeight;
        }
        if (!rows.isEmpty()) contentHeight += verticalGap * (rows.size() - 1);
        if (rows.isEmpty() && getChildCount() > 0) {
            View child = getChildAt(0);
            measureChild(child, widthMeasureSpec, heightMeasureSpec);
            maxRowWidth = child.getMeasuredWidth();
            contentHeight = child.getMeasuredHeight() + verticalPadding * 2;
        }

        int minimumWidth = dp(CANVAS_MIN_WIDTH_DP);
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            minimumWidth = Math.max(minimumWidth,
                    MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight());
        }
        int desiredWidth = Math.max(minimumWidth, maxRowWidth + horizontalPadding * 2);
        int desiredHeight = Math.max(getSuggestedMinimumHeight(), contentHeight);
        setMeasuredDimension(resolveGraphWidth(widthMeasureSpec, desiredWidth),
                resolveSize(desiredHeight, heightMeasureSpec));
    }

    private int resolveGraphWidth(int measureSpec, int desiredWidth) {
        // HorizontalScrollView normally supplies an UNSPECIFIED width. Keeping the desired
        // width here lets a wide generation remain horizontally scrollable.
        if (MeasureSpec.getMode(measureSpec) == MeasureSpec.UNSPECIFIED) return desiredWidth;
        return Math.max(desiredWidth, MeasureSpec.getSize(measureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (rows.isEmpty()) {
            if (getChildCount() == 0) return;
            View child = getChildAt(0);
            int childLeft = (getMeasuredWidth() - child.getMeasuredWidth()) / 2;
            int childTop = verticalPadding;
            child.layout(childLeft, childTop, childLeft + child.getMeasuredWidth(),
                    childTop + child.getMeasuredHeight());
            return;
        }

        int y = verticalPadding;
        for (List<View> row : rows.values()) {
            int rowWidth = 0;
            int rowHeight = 0;
            for (View child : row) {
                rowWidth += child.getMeasuredWidth();
                rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
            }
            rowWidth += horizontalGap * Math.max(0, row.size() - 1);
            int x = Math.max(horizontalPadding, (getMeasuredWidth() - rowWidth) / 2);
            for (View child : row) {
                int childTop = y + (rowHeight - child.getMeasuredHeight()) / 2;
                child.layout(x, childTop, x + child.getMeasuredWidth(),
                        childTop + child.getMeasuredHeight());
                x += child.getMeasuredWidth() + horizontalGap;
            }
            y += rowHeight + verticalGap;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        for (Edge edge : edges) drawEdge(canvas, edge);
    }

    private void drawEdge(Canvas canvas, Edge edge) {
        View from = nodeViews.get(edge.fromUserId);
        View to = nodeViews.get(edge.toUserId);
        if (from == null || to == null || from.getWidth() == 0 || to.getWidth() == 0) return;

        if (Math.abs(from.getTop() - to.getTop()) <= dp(4)) {
            View left = from.getLeft() <= to.getLeft() ? from : to;
            View right = left == from ? to : from;
            float y = left.getTop() + left.getHeight() / 2f;
            float start = left.getRight() + dp(3);
            float end = right.getLeft() - dp(3);
            if (end > start) canvas.drawLine(start, y, end, y, edgePaint);
            return;
        }

        View upper = from.getTop() < to.getTop() ? from : to;
        View lower = upper == from ? to : from;
        float startX = upper.getLeft() + upper.getWidth() / 2f;
        float startY = upper.getBottom();
        float endX = lower.getLeft() + lower.getWidth() / 2f;
        float endY = lower.getTop();
        float middleY = startY + (endY - startY) / 2f;
        edgePath.reset();
        edgePath.moveTo(startX, startY);
        edgePath.lineTo(startX, middleY);
        edgePath.lineTo(endX, middleY);
        edgePath.lineTo(endX, endY);
        canvas.drawPath(edgePath, edgePaint);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p != null;
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return new LayoutParams(p);
    }

    @Override
    public LayoutParams generateLayoutParams(android.util.AttributeSet attrs) {
        return new LayoutParams(getContext(), attrs);
    }
}
