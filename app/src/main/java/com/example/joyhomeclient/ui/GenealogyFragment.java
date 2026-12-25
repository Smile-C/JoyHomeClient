package com.example.joyhomeclient.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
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
import com.example.joyhomeclient.model.FamilyMember;
import com.example.joyhomeclient.model.FamilyOverview;
import com.example.joyhomeclient.model.FamilyRelationship;
import com.example.joyhomeclient.model.UpdateRelationshipRequest;
import com.example.joyhomeclient.network.ApiClient;
import com.example.joyhomeclient.util.AvatarBinder;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** 族谱页：按辈分分层展示家庭关系网，点击成员可以修改关系。 */
public class GenealogyFragment extends Fragment {

    private static final float NAV_CLEARANCE_DP = 104f;
    private static final String[] RELATIONS = {
            "父亲", "母亲", "儿子", "女儿", "妻子", "丈夫",
            "哥哥", "姐姐", "弟弟", "妹妹", "其他亲属"
    };

    private TextView tvFamilyName;
    private TextView tvSubtitle;
    private TextView tvError;
    private ProgressBar progressBar;
    private View errorContainer;
    private View btnRetry;
    private GenealogyGraphView graphView;
    private Call<ApiResponse<FamilyOverview>> familyCall;
    private Call<ApiResponse<Void>> relationCall;
    private long currentUserId;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_genealogy, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tvFamilyName = view.findViewById(R.id.tv_family_name);
        tvSubtitle = view.findViewById(R.id.tv_genealogy_subtitle);
        tvError = view.findViewById(R.id.tv_genealogy_error);
        progressBar = view.findViewById(R.id.genealogy_progress);
        errorContainer = view.findViewById(R.id.genealogy_error_container);
        btnRetry = view.findViewById(R.id.btn_genealogy_retry);
        graphView = view.findViewById(R.id.family_tree_container);
        applyInsets(view);
        btnRetry.setOnClickListener(v -> loadFamily());
        loadFamily();
    }

    @Override
    public void onDestroyView() {
        if (familyCall != null) familyCall.cancel();
        if (relationCall != null) relationCall.cancel();
        super.onDestroyView();
    }

    private void applyInsets(@NonNull View root) {
        final View content = root.findViewById(R.id.genealogy_content);
        final int baseTop = content.getPaddingTop();
        final int baseBottom = content.getPaddingBottom();
        final int clearance = Math.round(NAV_CLEARANCE_DP
                * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            content.setPadding(content.getPaddingLeft(), baseTop + bars.top,
                    content.getPaddingRight(), baseBottom + bars.bottom + clearance);
            return insets;
        });
    }

    private void loadFamily() {
        if (!isAdded() || getContext() == null) return;
        if (familyCall != null) familyCall.cancel();
        showLoading();
        familyCall = ApiClient.getFamilyApi(requireContext()).getMyFamily(
                "Bearer " + SessionManager.getToken(requireContext()));
        familyCall.enqueue(new Callback<ApiResponse<FamilyOverview>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<FamilyOverview>> call,
                                   @NonNull Response<ApiResponse<FamilyOverview>> response) {
                if (!isAdded() || getView() == null || call != familyCall) return;
                familyCall = null;
                ApiResponse<FamilyOverview> body = response.body();
                if (body != null && body.getCode() == 401) {
                    MainActivity host = host();
                    if (host != null) host.handleSessionExpired();
                    return;
                }
                if (!response.isSuccessful() || body == null || !body.isSuccess()
                        || body.getData() == null) {
                    showError(body == null ? getString(R.string.error_http, response.code())
                            : body.getMessage());
                    return;
                }
                showFamily(body.getData());
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<FamilyOverview>> call,
                                  @NonNull Throwable t) {
                if (!isAdded() || getView() == null || call != familyCall || call.isCanceled()) return;
                familyCall = null;
                showError(t instanceof IOException ? getString(R.string.error_network)
                        : getString(R.string.error_request, String.valueOf(t.getMessage())));
            }
        });
    }

    private void showLoading() {
        progressBar.setVisibility(View.VISIBLE);
        errorContainer.setVisibility(View.GONE);
        graphView.setGraph(Collections.emptyList(), Collections.emptyList());
        tvFamilyName.setText(R.string.genealogy_loading);
        tvSubtitle.setText(R.string.loading_members);
    }

    private void showError(String message) {
        progressBar.setVisibility(View.GONE);
        errorContainer.setVisibility(View.VISIBLE);
        tvError.setText(TextUtils.isEmpty(message) ? getString(R.string.error_current_user) : message);
    }

    private void showFamily(@NonNull FamilyOverview family) {
        progressBar.setVisibility(View.GONE);
        errorContainer.setVisibility(View.GONE);
        tvFamilyName.setText(TextUtils.isEmpty(family.getName())
                ? getString(R.string.genealogy_title) : family.getName());
        List<FamilyMember> members = family.getMembers() == null
                ? Collections.emptyList() : family.getMembers();
        currentUserId = family.getCurrentUserId();
        if (currentUserId == 0 && !members.isEmpty()) currentUserId = members.get(0).getUserId();
        tvSubtitle.setText(getString(R.string.genealogy_member_count, members.size()));
        buildTree(members, family.getRelationships());
    }

    private void buildTree(@NonNull List<FamilyMember> members,
                           @Nullable List<FamilyRelationship> relationships) {
        if (members.isEmpty()) {
            graphView.setEmptyMessage(getString(R.string.empty_members));
            graphView.setGraph(Collections.emptyList(), Collections.emptyList());
            return;
        }

        Map<Long, FamilyMember> memberById = new HashMap<>();
        for (FamilyMember member : members) memberById.put(member.getUserId(), member);
        Map<Long, List<FamilyRelationship>> outgoing = new HashMap<>();
        if (relationships != null) {
            for (FamilyRelationship relationship : relationships) {
                outgoing.computeIfAbsent(relationship.getFromUserId(), ignored -> new ArrayList<>())
                        .add(relationship);
            }
        }

        Map<Long, Integer> levels = new HashMap<>();
        if (memberById.containsKey(currentUserId)) levels.put(currentUserId, 0);
        Queue<Long> queue = new ArrayDeque<>();
        if (levels.containsKey(currentUserId)) queue.add(currentUserId);
        while (!queue.isEmpty()) {
            long from = queue.remove();
            int level = levels.get(from);
            for (FamilyRelationship relationship : outgoing.getOrDefault(from, Collections.emptyList())) {
                long to = relationship.getToUserId();
                if (!memberById.containsKey(to) || levels.containsKey(to)) continue;
                int next = level;
                if ("PARENT".equalsIgnoreCase(relationship.getRelationCode())) next--;
                if ("CHILD".equalsIgnoreCase(relationship.getRelationCode())) next++;
                levels.put(to, next);
                queue.add(to);
            }
        }
        for (FamilyMember member : members) levels.putIfAbsent(member.getUserId(), 0);

        Map<Integer, List<FamilyMember>> rows = new TreeMap<>();
        for (FamilyMember member : members) {
            rows.computeIfAbsent(levels.get(member.getUserId()), ignored -> new ArrayList<>())
                    .add(member);
        }
        List<GenealogyGraphView.Node> nodes = new ArrayList<>();
        for (Map.Entry<Integer, List<FamilyMember>> entry : rows.entrySet()) {
            for (FamilyMember member : entry.getValue()) {
                View node = LayoutInflater.from(requireContext())
                        .inflate(R.layout.item_genealogy_node, graphView, false);
                bindNode(node, member);
                nodes.add(new GenealogyGraphView.Node(member.getUserId(), entry.getKey(), node));
            }
        }
        List<GenealogyGraphView.Edge> edges = new ArrayList<>();
        if (relationships != null) {
            for (FamilyRelationship relationship : relationships) {
                edges.add(new GenealogyGraphView.Edge(relationship.getFromUserId(),
                        relationship.getToUserId(), relationship.getRelationCode()));
            }
        }
        graphView.setEmptyMessage(getString(R.string.empty_members));
        graphView.setGraph(nodes, edges);
    }

    private void bindNode(@NonNull View node, @NonNull FamilyMember member) {
        String name = TextUtils.isEmpty(member.getName())
                ? getString(R.string.user_unnamed) : member.getName();
        AvatarBinder.bind(node.findViewById(R.id.tv_avatar), node.findViewById(R.id.iv_avatar),
                name, member.getAvatar());
        View avatarFrame = node.findViewById(R.id.avatar_frame);
        avatarFrame.setBackgroundResource(member.getUserId() == currentUserId
                ? R.drawable.bg_genealogy_avatar_ring_current
                : R.drawable.bg_genealogy_avatar_ring);
        ((TextView) node.findViewById(R.id.tv_name)).setText(name);
        String relation = member.getUserId() == currentUserId
                ? getString(R.string.relation_self)
                : (TextUtils.isEmpty(member.getRelation())
                ? getString(R.string.user_default_relation) : member.getRelation());
        ((TextView) node.findViewById(R.id.tv_relation)).setText(relation);
        if (member.getUserId() != currentUserId) node.setOnClickListener(v -> showEditRelationDialog(member));
    }

    private void showEditRelationDialog(@NonNull FamilyMember member) {
        String current = TextUtils.isEmpty(member.getRelation()) ? "" : member.getRelation();
        int checked = 0;
        for (int i = 0; i < RELATIONS.length; i++) {
            if (RELATIONS[i].equals(current)) {
                checked = i;
                break;
            }
        }
        final int[] selected = {checked};
        new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.edit_relation_title, member.getName()))
                .setSingleChoiceItems(RELATIONS, checked, (dialog, which) -> selected[0] = which)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.action_save, (dialog, which) ->
                        updateRelationship(member.getUserId(), RELATIONS[selected[0]]))
                .show();
    }

    private void updateRelationship(long targetUserId, String relation) {
        if (relationCall != null || !isAdded()) return;
        relationCall = ApiClient.getFamilyApi(requireContext()).updateRelationship(
                "Bearer " + SessionManager.getToken(requireContext()), targetUserId,
                new UpdateRelationshipRequest(relation));
        relationCall.enqueue(new Callback<ApiResponse<Void>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                   @NonNull Response<ApiResponse<Void>> response) {
                if (!isAdded() || call != relationCall) return;
                relationCall = null;
                ApiResponse<Void> body = response.body();
                if (response.isSuccessful() && body != null && body.isSuccess()) {
                    Toast.makeText(requireContext(), R.string.relation_updated,
                            Toast.LENGTH_SHORT).show();
                    loadFamily();
                } else {
                    Toast.makeText(requireContext(), body == null
                            ? getString(R.string.error_http, response.code()) : body.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<Void>> call, @NonNull Throwable t) {
                if (!isAdded() || call != relationCall || call.isCanceled()) return;
                relationCall = null;
                Toast.makeText(requireContext(), R.string.error_network, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Nullable
    private MainActivity host() {
        Activity activity = getActivity();
        return activity instanceof MainActivity ? (MainActivity) activity : null;
    }
}
