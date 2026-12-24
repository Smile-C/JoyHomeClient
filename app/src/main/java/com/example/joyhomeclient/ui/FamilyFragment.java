package com.example.joyhomeclient.ui;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.joyhomeclient.MainActivity;
import com.example.joyhomeclient.R;
import com.example.joyhomeclient.adapter.UserAdapter;
import com.example.joyhomeclient.data.PresenceManager;
import com.example.joyhomeclient.data.ProfileEvents;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.network.ApiClient;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 家庭页：展示家庭成员列表与在线状态。 */
public class FamilyFragment extends Fragment implements PresenceManager.Listener {

    private static final String TAG = "FamilyFragment";
    /** 底部悬浮导航栏（68dp + 20dp 悬浮间距 + 余量）占用的内容高度。 */
    private static final float NAV_CLEARANCE_DP = 104f;
    private static final long LIST_REFRESH_INTERVAL_MS = 10_000L;

    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private View errorContainer;
    private TextView tvError;
    private TextView tvSubtitle;
    private Button btnRetry;

    private UserAdapter adapter;
    private Call<ApiResponse<List<User>>> usersCall;

    private final Handler refreshHandler = new Handler(Looper.getMainLooper());

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAdded() || adapter == null) {
                return;
            }
            loadUsers(true);
            refreshHandler.postDelayed(this, LIST_REFRESH_INTERVAL_MS);
        }
    };

    private Set<Long> onlineUserIds = Collections.emptySet();
    private List<User> loadedUsers = Collections.emptyList();
    private boolean usersShown;
    private boolean presenceReady;
    /** 上次已同步的资料版本号，用于判断是否需要重新拉取列表。 */
    private int seenProfileVersion = ProfileEvents.version();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_family, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindViews(view);
        applyInsets(view);

        adapter = new UserAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        btnRetry.setOnClickListener(v -> loadUsers());
        loadUsers();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (adapter == null) {
            return;
        }
        PresenceManager.get().setListener(this);
        PresenceManager.get().requestImmediateConnection(requireContext());
        refreshHandler.removeCallbacks(refreshRunnable);
        refreshHandler.postDelayed(refreshRunnable, LIST_REFRESH_INTERVAL_MS);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (adapter == null) {
            return;
        }
        // 每次回到首页都从服务端刷新，及时反映数据库的增删改。
        seenProfileVersion = ProfileEvents.version();
        loadUsers(true);
    }

    @Override
    public void onStop() {
        PresenceManager.get().clearListener(this);
        refreshHandler.removeCallbacks(refreshRunnable);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        PresenceManager.get().clearListener(this);
        if (usersCall != null) {
            usersCall.cancel();
            usersCall = null;
        }
        refreshHandler.removeCallbacks(refreshRunnable);
        recyclerView.setAdapter(null);
        adapter = null;
        super.onDestroyView();
    }

    @Override
    public void onPresenceChanged(@NonNull Set<Long> onlineUserIds) {
        if (!isAdded() || adapter == null || getView() == null) {
            return;
        }
        this.onlineUserIds = onlineUserIds;
        presenceReady = true;
        adapter.setOnlineUserIds(onlineUserIds);
        updateSubtitle();
    }

    @Override
    public void onUnauthorized() {
        MainActivity host = mainActivity();
        if (host != null) {
            host.handleSessionExpired();
        }
    }

    private void bindViews(@NonNull View view) {
        recyclerView = view.findViewById(R.id.recycler_users);
        progressBar = view.findViewById(R.id.progress);
        errorContainer = view.findViewById(R.id.error_container);
        tvError = view.findViewById(R.id.tv_error);
        tvSubtitle = view.findViewById(R.id.tv_subtitle);
        btnRetry = view.findViewById(R.id.btn_retry);
    }

    /** 顶部让出状态栏给蓝色头部背景，列表底部为悬浮导航栏留出滚动空间。 */
    private void applyInsets(@NonNull View root) {
        final View header = root.findViewById(R.id.header);
        final int headerPaddingTop = header.getPaddingTop();
        final int navClearance = Math.round(
                NAV_CLEARANCE_DP * getResources().getDisplayMetrics().density);
        final int listPaddingBottom = recyclerView.getPaddingBottom();
        final int errorPaddingBottom = errorContainer.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            header.setPadding(
                    header.getPaddingLeft(),
                    headerPaddingTop + bars.top,
                    header.getPaddingRight(),
                    header.getPaddingBottom());
            recyclerView.setPadding(
                    recyclerView.getPaddingLeft(),
                    recyclerView.getPaddingTop(),
                    recyclerView.getPaddingRight(),
                    listPaddingBottom + bars.bottom + navClearance);
            errorContainer.setPadding(
                    errorContainer.getPaddingLeft(),
                    errorContainer.getPaddingTop(),
                    errorContainer.getPaddingRight(),
                    errorPaddingBottom + bars.bottom + navClearance / 2);
            return windowInsets;
        });
    }

    private void loadUsers() {
        loadUsers(false);
    }

    /**
     * @param silent true 时保留当前列表内容静默刷新（用于资料更新后回流），失败也不打断用户
     */
    private void loadUsers(boolean silent) {
        if (adapter == null) {
            return;
        }
        if (!silent) {
            showLoading();
        }
        if (usersCall != null) {
            usersCall.cancel();
        }
        Call<ApiResponse<List<User>>> request = ApiClient.getUserApi(requireContext()).getUsers();
        usersCall = request;
        request.enqueue(new Callback<ApiResponse<List<User>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<User>>> call,
                                   @NonNull Response<ApiResponse<List<User>>> response) {
                if (call != usersCall || !isAdded() || adapter == null || getView() == null) {
                    return;
                }
                usersCall = null;
                if (!response.isSuccessful() || response.body() == null) {
                    if (silent) {
                        return;
                    }
                    showError(getString(R.string.error_http, response.code()));
                    return;
                }
                ApiResponse<List<User>> body = response.body();
                if (body.getCode() == 401) {
                    MainActivity host = mainActivity();
                    if (host != null) {
                        host.handleSessionExpired();
                    }
                    return;
                }
                if (!body.isSuccess()) {
                    if (silent) {
                        return;
                    }
                    showError(getString(R.string.error_api,
                            String.valueOf(body.getMessage()), body.getCode()));
                    return;
                }
                List<User> users = body.getData() == null
                        ? Collections.emptyList()
                        : body.getData();
                showUsers(users);
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<User>>> call,
                                  @NonNull Throwable t) {
                if (call != usersCall || !isAdded() || adapter == null || getView() == null
                        || call.isCanceled()) {
                    return;
                }
                usersCall = null;
                Log.e(TAG, "loadUsers failed", t);
                if (silent) {
                    return;
                }
                if (t instanceof IOException) {
                    showError(getString(R.string.error_network));
                } else {
                    showError(getString(R.string.error_request, String.valueOf(t.getMessage())));
                }
            }
        });
    }

    private void showLoading() {
        usersShown = false;
        progressBar.setVisibility(View.VISIBLE);
        recyclerView.setVisibility(View.GONE);
        errorContainer.setVisibility(View.GONE);
        tvSubtitle.setText(R.string.loading_members);
    }

    private void showUsers(List<User> users) {
        progressBar.setVisibility(View.GONE);
        if (users.isEmpty()) {
            usersShown = false;
            recyclerView.setVisibility(View.GONE);
            errorContainer.setVisibility(View.VISIBLE);
            btnRetry.setVisibility(View.VISIBLE);
            tvError.setText(R.string.empty_members);
            tvSubtitle.setText(R.string.empty_subtitle);
            return;
        }
        loadedUsers = users;
        usersShown = true;
        adapter.submitList(users);
        recyclerView.setVisibility(View.VISIBLE);
        errorContainer.setVisibility(View.GONE);
        updateSubtitle();
    }

    private void showError(String message) {
        usersShown = false;
        progressBar.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        errorContainer.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.VISIBLE);
        tvError.setText(message);
        tvSubtitle.setText(R.string.load_failed_short);
    }

    /** 成员数 + 在线人数；在线快照未到达前只显示成员数，避免出现“0 人在线”。 */
    private void updateSubtitle() {
        if (!usersShown || loadedUsers.isEmpty() || tvSubtitle == null) {
            return;
        }
        if (!presenceReady) {
            tvSubtitle.setText(getString(R.string.members_count, loadedUsers.size()));
            return;
        }
        int onlineCount = 0;
        for (User user : loadedUsers) {
            if (onlineUserIds.contains(user.getId())) {
                onlineCount++;
            }
        }
        tvSubtitle.setText(getString(
                R.string.members_online_count, loadedUsers.size(), onlineCount));
    }

    @Nullable
    private MainActivity mainActivity() {
        Activity activity = getActivity();
        return activity instanceof MainActivity ? (MainActivity) activity : null;
    }
}
