package com.example.joyhomeclient.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.example.joyhomeclient.R;

/** 记账页：先放置占位内容，后续接入收支记录。 */
public class LedgerFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_ledger, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        final View header = view.findViewById(R.id.header);
        final View content = view.findViewById(R.id.ledger_content);
        final int headerPaddingTop = header.getPaddingTop();
        final float density = getResources().getDisplayMetrics().density;
        // 居中卡片上移，避免被悬浮导航栏遮挡。
        final int contentBottomPadding = Math.round(88f * density);
        ViewCompat.setOnApplyWindowInsetsListener(view, (root, windowInsets) -> {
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
                    contentBottomPadding + bars.bottom);
            return windowInsets;
        });
    }
}
