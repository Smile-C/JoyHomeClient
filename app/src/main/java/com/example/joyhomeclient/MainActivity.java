package com.example.joyhomeclient;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.joyhomeclient.adapter.UserAdapter;
import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.User;
import com.example.joyhomeclient.network.ApiClient;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends Activity {

    private static final String TAG = "MainActivity";

    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private View errorContainer;
    private TextView tvError;
    private TextView tvSubtitle;
    private Button btnRetry;

    private UserAdapter adapter;
    private Call<ApiResponse<List<User>>> currentCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        bindViews();
        applyWindowInsets();

        adapter = new UserAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        btnRetry.setOnClickListener(v -> loadUsers());
        loadUsers();
    }

    private void bindViews() {
        recyclerView = findViewById(R.id.recycler_users);
        progressBar = findViewById(R.id.progress);
        errorContainer = findViewById(R.id.error_container);
        tvError = findViewById(R.id.tv_error);
        tvSubtitle = findViewById(R.id.tv_subtitle);
        btnRetry = findViewById(R.id.btn_retry);
    }

    /** 以 edge-to-edge 方式处理状态栏 / 导航栏 inset：顶部让头部背景延伸到状态栏后面。 */
    private void applyWindowInsets() {
        final View header = findViewById(R.id.header);
        final int headerPaddingTop = header.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(header, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(
                    view.getPaddingLeft(),
                    headerPaddingTop + bars.top,
                    view.getPaddingRight(),
                    view.getPaddingBottom());
            return windowInsets;
        });

        final View root = findViewById(R.id.root);
        final int rootPaddingBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(
                    view.getPaddingLeft(),
                    view.getPaddingTop(),
                    view.getPaddingRight(),
                    rootPaddingBottom + bars.bottom);
            return windowInsets;
        });
    }

    private void loadUsers() {
        showLoading();
        if (currentCall != null) {
            currentCall.cancel();
        }
        currentCall = ApiClient.getUserApi().getUsers();
        currentCall.enqueue(new Callback<ApiResponse<List<User>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<User>>> call,
                                   @NonNull Response<ApiResponse<List<User>>> response) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!response.isSuccessful() || response.body() == null) {
                    showError(getString(R.string.error_http, response.code()));
                    return;
                }
                ApiResponse<List<User>> body = response.body();
                if (!body.isSuccess()) {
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
                if (isFinishing() || isDestroyed() || call.isCanceled()) {
                    return;
                }
                Log.e(TAG, "loadUsers failed", t);
                if (t instanceof IOException) {
                    showError(getString(R.string.error_network));
                } else {
                    showError(getString(R.string.error_request, String.valueOf(t.getMessage())));
                }
            }
        });
    }

    private void showLoading() {
        progressBar.setVisibility(View.VISIBLE);
        recyclerView.setVisibility(View.GONE);
        errorContainer.setVisibility(View.GONE);
        tvSubtitle.setText(R.string.loading_members);
    }

    private void showUsers(List<User> users) {
        progressBar.setVisibility(View.GONE);
        if (users.isEmpty()) {
            recyclerView.setVisibility(View.GONE);
            errorContainer.setVisibility(View.VISIBLE);
            btnRetry.setVisibility(View.VISIBLE);
            tvError.setText(R.string.empty_members);
            tvSubtitle.setText(R.string.empty_subtitle);
            return;
        }
        adapter.submitList(users);
        recyclerView.setVisibility(View.VISIBLE);
        errorContainer.setVisibility(View.GONE);
        tvSubtitle.setText(getString(R.string.members_count, users.size()));
    }

    private void showError(String message) {
        progressBar.setVisibility(View.GONE);
        recyclerView.setVisibility(View.GONE);
        errorContainer.setVisibility(View.VISIBLE);
        btnRetry.setVisibility(View.VISIBLE);
        tvError.setText(message);
        tvSubtitle.setText(R.string.load_failed_short);
    }

    @Override
    protected void onDestroy() {
        if (currentCall != null) {
            currentCall.cancel();
        }
        super.onDestroy();
    }
}
