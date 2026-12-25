package com.example.joyhomeclient.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.joyhomeclient.MainActivity;
import com.example.joyhomeclient.MemberDetailActivity;
import com.example.joyhomeclient.R;
import com.example.joyhomeclient.adapter.UserAdapter;
import com.example.joyhomeclient.data.PresenceManager;
import com.example.joyhomeclient.data.ProfileEvents;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.CreateInvitationRequest;
import com.example.joyhomeclient.model.FamilyInvitation;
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
    private static final String[] RELATIONS = {
            "父亲", "母亲", "儿子", "女儿", "妻子", "丈夫",
            "哥哥", "姐姐", "弟弟", "妹妹", "其他亲属"
    };

    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private View errorContainer;
    private TextView tvError;
    private TextView tvSubtitle;
    private Button btnRetry;
    private Button btnInvite;
    private Button btnJoin;

    private UserAdapter adapter;
    private Call<ApiResponse<List<User>>> usersCall;
    private Call<ApiResponse<FamilyInvitation>> invitationCall;
    private Call<ApiResponse<List<FamilyInvitation>>> pendingCall;
    private boolean pendingChecked;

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
    private boolean hasLoadedUsers;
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
        adapter.setOnUserClickListener(this::openMemberDetail);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        btnRetry.setOnClickListener(v -> loadUsers());
        btnInvite.setOnClickListener(v -> chooseRelationAndInvite());
        btnJoin.setOnClickListener(v -> showJoinDialog());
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
        // 首次显示时 onViewCreated 已经发起请求，避免 onResume 再发起一次重复请求。
        // 资料编辑成功后，版本变化才触发静默刷新。
        int currentVersion = ProfileEvents.version();
        if (hasLoadedUsers && currentVersion != seenProfileVersion) {
            seenProfileVersion = currentVersion;
            loadUsers(true);
        }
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
        if (invitationCall != null) invitationCall.cancel();
        if (pendingCall != null) pendingCall.cancel();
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
        btnInvite = view.findViewById(R.id.btn_invite_member);
        btnJoin = view.findViewById(R.id.btn_join_family);
    }

    private void openMemberDetail(@NonNull User user) {
        if (!isAdded()) return;
        Intent intent = new Intent(requireContext(), MemberDetailActivity.class);
        intent.putExtra(MemberDetailActivity.EXTRA_USER, user);
        intent.putExtra(MemberDetailActivity.EXTRA_ONLINE, onlineUserIds.contains(user.getId()));
        startActivity(intent);
    }

    /** 顶部避开状态栏，列表底部为悬浮导航栏留出滚动空间。 */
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
        Call<ApiResponse<List<User>>> request = ApiClient.getUserApi(requireContext()).getUsers(
                "Bearer " + com.example.joyhomeclient.data.SessionManager.getToken(requireContext()));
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
                hasLoadedUsers = true;
                seenProfileVersion = ProfileEvents.version();
                showUsers(users);
                loadPendingInvitations();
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
        btnInvite.setEnabled(false);
        btnJoin.setEnabled(false);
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
            btnInvite.setEnabled(true);
            btnJoin.setEnabled(true);
            return;
        }
        loadedUsers = users;
        usersShown = true;
        adapter.submitList(users);
        recyclerView.setVisibility(View.VISIBLE);
        errorContainer.setVisibility(View.GONE);
        btnInvite.setEnabled(true);
        btnJoin.setEnabled(true);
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
        btnInvite.setEnabled(true);
        btnJoin.setEnabled(true);
    }

    private void loadPendingInvitations() {
        if (!isAdded() || pendingChecked || pendingCall != null) return;
        pendingCall = ApiClient.getFamilyApi(requireContext()).getPendingInvitations(
                "Bearer " + com.example.joyhomeclient.data.SessionManager.getToken(requireContext()));
        pendingCall.enqueue(new Callback<ApiResponse<List<FamilyInvitation>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<FamilyInvitation>>> call,
                                   @NonNull Response<ApiResponse<List<FamilyInvitation>>> response) {
                if (!isAdded() || call != pendingCall) return;
                pendingCall = null;
                pendingChecked = true;
                ApiResponse<List<FamilyInvitation>> body = response.body();
                if (!response.isSuccessful() || body == null || !body.isSuccess()
                        || body.getData() == null || body.getData().isEmpty()) return;
                showPendingInvitation(body.getData().get(0));
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<FamilyInvitation>>> call,
                                  @NonNull Throwable t) {
                if (call == pendingCall) pendingCall = null;
            }
        });
    }

    private void showPendingInvitation(@NonNull FamilyInvitation invitation) {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.pending_invite_title)
                .setMessage(getString(R.string.pending_invite_message,
                        invitation.getInviterName(), invitation.getFamilyName(),
                        invitation.getRelation()))
                .setNegativeButton(R.string.pending_invite_later, null)
                .setPositiveButton(R.string.pending_invite_accept,
                        (dialog, which) -> acceptInvitation(invitation.getCode()))
                .show();
    }

    private void chooseRelationAndInvite() {
        if (!isAdded()) return;
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.invite_relation_title)
                .setItems(RELATIONS, (dialog, which) -> createInvitation(RELATIONS[which]))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void createInvitation(String relation) {
        if (invitationCall != null || !isAdded()) return;
        btnInvite.setEnabled(false);
        btnJoin.setEnabled(false);
        invitationCall = ApiClient.getFamilyApi(requireContext()).createInvitation(
                "Bearer " + com.example.joyhomeclient.data.SessionManager.getToken(requireContext()),
                new CreateInvitationRequest(relation));
        invitationCall.enqueue(new Callback<ApiResponse<FamilyInvitation>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<FamilyInvitation>> call,
                                   @NonNull Response<ApiResponse<FamilyInvitation>> response) {
                if (!isAdded() || call != invitationCall) return;
                invitationCall = null;
                btnInvite.setEnabled(true);
                btnJoin.setEnabled(true);
                ApiResponse<FamilyInvitation> body = response.body();
                if (!response.isSuccessful() || body == null || !body.isSuccess()
                        || body.getData() == null) {
                    Toast.makeText(requireContext(), body == null
                            ? getString(R.string.error_http, response.code()) : body.getMessage(),
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                showInvitation(body.getData());
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<FamilyInvitation>> call,
                                  @NonNull Throwable t) {
                if (!isAdded() || call != invitationCall || call.isCanceled()) return;
                invitationCall = null;
                btnInvite.setEnabled(true);
                btnJoin.setEnabled(true);
                Toast.makeText(requireContext(), R.string.error_network, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showInvitation(@NonNull FamilyInvitation invitation) {
        String code = invitation.getCode();
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.invite_created_title)
                .setMessage(getString(R.string.invite_created_message,
                        invitation.getRelation(), code == null ? "" : code))
                .setNegativeButton(R.string.close, null)
                .setPositiveButton(R.string.copy_invite_code, (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) requireContext()
                            .getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("JoyHome邀请码", code));
                        Toast.makeText(requireContext(), R.string.invite_code_copied,
                                Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void showJoinDialog() {
        EditText input = new EditText(requireContext());
        input.setSingleLine(true);
        input.setHint(R.string.hint_invite_code);
        input.setPadding(24, 8, 24, 8);
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.join_family)
                .setMessage(R.string.join_family_message)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.join, (dialog, which) -> acceptInvitation(
                        input.getText().toString().trim().toUpperCase(java.util.Locale.ROOT)))
                .show();
    }

    private void acceptInvitation(String code) {
        if (TextUtils.isEmpty(code) || !isAdded()) {
            Toast.makeText(requireContext(), R.string.hint_invite_code, Toast.LENGTH_SHORT).show();
            return;
        }
        btnInvite.setEnabled(false);
        btnJoin.setEnabled(false);
        ApiClient.getFamilyApi(requireContext()).acceptInvitation(
                "Bearer " + com.example.joyhomeclient.data.SessionManager.getToken(requireContext()), code)
                .enqueue(new Callback<ApiResponse<Void>>() {
                    @Override
                    public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                           @NonNull Response<ApiResponse<Void>> response) {
                        if (!isAdded()) return;
                        btnInvite.setEnabled(true);
                        btnJoin.setEnabled(true);
                        ApiResponse<Void> body = response.body();
                        if (response.isSuccessful() && body != null && body.isSuccess()) {
                            pendingChecked = true;
                            Toast.makeText(requireContext(), R.string.join_family_success,
                                    Toast.LENGTH_SHORT).show();
                            loadUsers();
                        } else {
                            Toast.makeText(requireContext(), body == null
                                    ? getString(R.string.error_http, response.code()) : body.getMessage(),
                                    Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onFailure(@NonNull Call<ApiResponse<Void>> call, @NonNull Throwable t) {
                        if (!isAdded() || call.isCanceled()) return;
                        btnInvite.setEnabled(true);
                        btnJoin.setEnabled(true);
                        Toast.makeText(requireContext(), R.string.error_network,
                                Toast.LENGTH_SHORT).show();
                    }
                });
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
