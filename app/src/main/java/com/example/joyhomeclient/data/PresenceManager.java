package com.example.joyhomeclient.data;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.PresenceRequest;
import com.example.joyhomeclient.model.PresenceSnapshot;
import com.example.joyhomeclient.network.ApiClient;
import com.google.gson.Gson;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import retrofit2.Call;
import retrofit2.Callback;

/**
 * 在线状态管理：App 在前台且已登录时保持 WebSocket 长连接。
 *
 * <p>连接建立即在线，连接关闭即离线；服务端在线集合变化后会立即推送。
 * 客户端每 2 秒发送一次 ping，同时用 HTTP 心跳兜底，避免代理不支持 WebSocket 时状态为空。
 * 在线只表示 App 正在被使用，和 token 是否仍在有效期内无关。</p>
 */
public final class PresenceManager {

    /**
     * 在线状态回调，均在主线程执行。
     */
    public interface Listener {

        void onPresenceChanged(@NonNull Set<Long> onlineUserIds);

        void onUnauthorized();
    }

    private static final String TAG = "PresenceManager";

    /** 应用层 ping 间隔，需明显小于服务端 4 秒超时。 */
    private static final long PING_INTERVAL_MS = 2_000L;

    /** 切后台的防抖时间，避免旋转屏幕 / 页面切换误报离线。 */
    private static final long BACKGROUND_DEBOUNCE_MS = 1_000L;

    /** 断线重连退避时间。 */
    private static final long[] RECONNECT_DELAYS_MS = {1_000L, 2_000L, 3_000L, 5_000L};

    /** WebSocket 建连失败时的 HTTP 兜底心跳间隔。 */
    private static final long HTTP_HEARTBEAT_INTERVAL_MS = 2_000L;

    /** 短暂断线期间保留最近快照，超过该时间没有任何快照才清空。 */
    private static final long SNAPSHOT_STALE_TIMEOUT_MS = 5_500L;

    private static final Gson GSON = new Gson();

    private static final PresenceManager INSTANCE = new PresenceManager();

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable pingRunnable = this::sendPing;

    private final Runnable reconnectRunnable = this::connect;

    private final Runnable backgroundRunnable = this::confirmBackground;

    private final Runnable fallbackHeartbeatRunnable = this::sendFallbackHeartbeat;

    private final Runnable staleSnapshotRunnable = this::clearStaleSnapshot;

    private Context appContext;

    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();

    private Set<Long> onlineUserIds = Collections.emptySet();

    private boolean hasSnapshot;

    private boolean tracking;

    private boolean foreground;

    private int startedActivities;

    private WebSocket webSocket;

    private boolean connecting;

    private int reconnectAttempt;

    private boolean unauthorized;

    private boolean socketOpen;

    private Call<ApiResponse<PresenceSnapshot>> heartbeatCall;

    private long lastSnapshotAt;

    private PresenceManager() {
    }

    public static PresenceManager get() {
        return INSTANCE;
    }

    /** 在 Application.onCreate 中调用一次，开始跟踪 App 前后台。 */
    public void install(Application application) {
        if (tracking) {
            return;
        }
        tracking = true;
        appContext = application.getApplicationContext();
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                startedActivities++;
                handler.removeCallbacks(backgroundRunnable);
                if (!foreground) {
                    foreground = true;
                    unauthorized = false;
                    reconnectAttempt = 0;
                    startFallbackHeartbeat();
                    connect();
                }
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                startedActivities = Math.max(0, startedActivities - 1);
                if (startedActivities == 0) {
                    handler.removeCallbacks(backgroundRunnable);
                    handler.postDelayed(backgroundRunnable, BACKGROUND_DEBOUNCE_MS);
                }
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity,
                                                    @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
            }
        });
    }

    /** 页面注册回调；注册时立即收到当前缓存，断线时缓存为空。 */
    public void setListener(Listener newListener) {
        if (newListener == null) {
            return;
        }
        listeners.add(newListener);
        newListener.onPresenceChanged(onlineUserIds);
    }

    public void clearListener(Listener oldListener) {
        if (oldListener != null) {
            listeners.remove(oldListener);
        }
    }

    /** 登录 / 回到主页面后调用，确保长连接已经建立。 */
    public void requestImmediateConnection(Context context) {
        if (appContext == null) {
            appContext = context.getApplicationContext();
        }
        if (!foreground || TextUtils.isEmpty(SessionManager.getToken(appContext))) {
            return;
        }
        // 重新登录后允许再次建连（之前可能因 401 停止过）。
        unauthorized = false;
        reconnectAttempt = 0;
        startFallbackHeartbeat();
        connect();
    }

    /** 退出登录时调用：断开长连接并清空在线数据。 */
    public void onLogout(Context context) {
        if (appContext == null) {
            appContext = context.getApplicationContext();
        }
        handler.removeCallbacks(reconnectRunnable);
        sendOfflineHttp();
        stopFallbackHeartbeat();
        stopPing();
        disconnectSocket(true);
        clearSnapshot();
        hasSnapshot = false;
        onlineUserIds = Collections.emptySet();
        reconnectAttempt = 0;
        unauthorized = false;
        notifyPresenceChanged();
    }

    private void connect() {
        if (!foreground || connecting || webSocket != null || unauthorized || appContext == null) {
            return;
        }
        String token = SessionManager.getToken(appContext);
        if (TextUtils.isEmpty(token)) {
            return;
        }
        String url = buildSocketUrl(appContext);
        if (url == null) {
            Log.w(TAG, "invalid server url for presence socket");
            return;
        }

        connecting = true;
        socketOpen = false;
        handler.removeCallbacks(reconnectRunnable);
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + token)
                .build();
        webSocket = ApiClient.getWebSocketClient().newWebSocket(request, new SocketListener());
    }

    /**
     * OkHttp 的 HttpUrl 只接受 http/https，WebSocket 握手会自动带上 Upgrade 头。
     */
    private String buildSocketUrl(Context context) {
        HttpUrl base = HttpUrl.parse(ServerConfig.getBaseUrl(context));
        if (base == null) {
            return null;
        }
        return base.newBuilder()
                .addPathSegments("api/presence/ws")
                .addQueryParameter("deviceId", DeviceId.get(context))
                .build()
                .toString();
    }

    private void handleOpen(WebSocket socket) {
        if (socket != webSocket) {
            socket.close(1000, "stale connection");
            return;
        }
        connecting = false;
        reconnectAttempt = 0;
        unauthorized = false;
        socketOpen = true;
        Log.i(TAG, "presence socket connected: " + socket.request().url());
        startPing();
    }

    private void handleMessage(WebSocket socket, String text) {
        if (socket != webSocket) {
            return;
        }
        try {
            PresenceSnapshot snapshot = GSON.fromJson(text, PresenceSnapshot.class);
            if (snapshot != null) {
                handleSnapshot(snapshot);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "invalid presence message: " + text, e);
        }
    }

    private void handleClosed(WebSocket socket) {
        if (socket != webSocket) {
            return;
        }
        webSocket = null;
        connecting = false;
        socketOpen = false;
        stopPing();
        Log.w(TAG, "presence socket closed: code=" + socket.hashCode());
        // Keep the last snapshot during a short reconnect so the UI does not
        // flash to zero while the HTTP fallback is recovering the same state.
        scheduleStaleSnapshotClear();
        startFallbackHeartbeat();
        scheduleReconnect();
    }

    private void handleFailure(WebSocket socket, Throwable error, Response response) {
        if (socket != webSocket) {
            return;
        }
        webSocket = null;
        connecting = false;
        socketOpen = false;
        stopPing();
        int responseCode = response == null ? -1 : response.code();
        Log.w(TAG, "presence socket failure: HTTP=" + responseCode, error);
        if (responseCode == 401) {
            handleUnauthorized();
            return;
        }
        scheduleStaleSnapshotClear();
        startFallbackHeartbeat();
        scheduleReconnect();
    }

    private void handleSnapshot(PresenceSnapshot snapshot) {
        Set<Long> updated = Collections.emptySet();
        if (snapshot.getOnlineUserIds() != null && !snapshot.getOnlineUserIds().isEmpty()) {
            updated = Collections.unmodifiableSet(new HashSet<>(snapshot.getOnlineUserIds()));
        }
        // A foreground client is itself sending heartbeat, so a successful
        // snapshot with no IDs is transient/inconsistent. Keep the last valid
        // non-empty set instead of flashing the whole list to offline.
        if (foreground && hasSnapshot && !onlineUserIds.isEmpty() && updated.isEmpty()) {
            return;
        }
        boolean changed = !hasSnapshot || !updated.equals(onlineUserIds);
        hasSnapshot = true;
        lastSnapshotAt = System.currentTimeMillis();
        handler.removeCallbacks(staleSnapshotRunnable);
        onlineUserIds = updated;
        if (changed) {
            notifyPresenceChanged();
        }
    }

    private void scheduleStaleSnapshotClear() {
        handler.removeCallbacks(staleSnapshotRunnable);
        handler.postDelayed(staleSnapshotRunnable, SNAPSHOT_STALE_TIMEOUT_MS);
    }

    private void clearStaleSnapshot() {
        if (!foreground) {
            return;
        }
        long age = System.currentTimeMillis() - lastSnapshotAt;
        if (lastSnapshotAt == 0L || age >= SNAPSHOT_STALE_TIMEOUT_MS) {
            clearSnapshot();
        } else {
            handler.postDelayed(staleSnapshotRunnable,
                    SNAPSHOT_STALE_TIMEOUT_MS - age);
        }
    }

    private void clearSnapshot() {
        handler.removeCallbacks(staleSnapshotRunnable);
        boolean changed = hasSnapshot || !onlineUserIds.isEmpty();
        hasSnapshot = false;
        lastSnapshotAt = 0L;
        onlineUserIds = Collections.emptySet();
        if (changed) {
            notifyPresenceChanged();
        }
    }

    private void notifyPresenceChanged() {
        for (Listener listener : listeners) {
            listener.onPresenceChanged(onlineUserIds);
        }
    }

    private void startPing() {
        handler.removeCallbacks(pingRunnable);
        handler.post(pingRunnable);
    }

    private void stopPing() {
        handler.removeCallbacks(pingRunnable);
    }

    private void sendPing() {
        WebSocket socket = webSocket;
        if (!foreground || socket == null) {
            return;
        }
        if (!socket.send("ping")) {
            socket.cancel();
            return;
        }
        handler.postDelayed(pingRunnable, PING_INTERVAL_MS);
    }

    private void scheduleReconnect() {
        if (!foreground || unauthorized || appContext == null
                || TextUtils.isEmpty(SessionManager.getToken(appContext))) {
            return;
        }
        handler.removeCallbacks(reconnectRunnable);
        long delay = RECONNECT_DELAYS_MS[
                Math.min(reconnectAttempt, RECONNECT_DELAYS_MS.length - 1)];
        reconnectAttempt++;
        handler.postDelayed(reconnectRunnable, delay);
    }

    private void confirmBackground() {
        if (startedActivities > 0) {
            return;
        }
        foreground = false;
        handler.removeCallbacks(reconnectRunnable);
        sendOfflineHttp();
        stopFallbackHeartbeat();
        stopPing();
        disconnectSocket(true);
        clearSnapshot();
    }

    private void startFallbackHeartbeat() {
        handler.removeCallbacks(fallbackHeartbeatRunnable);
        handler.post(fallbackHeartbeatRunnable);
    }

    private void stopFallbackHeartbeat() {
        handler.removeCallbacks(fallbackHeartbeatRunnable);
        Call<ApiResponse<PresenceSnapshot>> call = heartbeatCall;
        heartbeatCall = null;
        if (call != null) {
            call.cancel();
        }
    }

    private void sendFallbackHeartbeat() {
        if (!foreground || unauthorized || appContext == null) {
            return;
        }
        String token = SessionManager.getToken(appContext);
        if (TextUtils.isEmpty(token)) {
            return;
        }
        if (heartbeatCall == null) {
            String authorization = "Bearer " + token;
            Call<ApiResponse<PresenceSnapshot>> call = ApiClient.getPresenceApi(appContext)
                    .heartbeat(authorization, new PresenceRequest(DeviceId.get(appContext)));
            heartbeatCall = call;
            call.enqueue(new Callback<ApiResponse<PresenceSnapshot>>() {
                @Override
                public void onResponse(@NonNull Call<ApiResponse<PresenceSnapshot>> callback,
                                       @NonNull retrofit2.Response<ApiResponse<PresenceSnapshot>> response) {
                    if (callback != heartbeatCall || !foreground) {
                        return;
                    }
                    heartbeatCall = null;
                    ApiResponse<PresenceSnapshot> body = response.body();
                    if (body != null && body.isSuccess() && body.getData() != null) {
                        handleSnapshot(body.getData());
                    } else if (body != null && body.getCode() == 401) {
                        handleUnauthorized();
                    }
                }

                @Override
                public void onFailure(@NonNull Call<ApiResponse<PresenceSnapshot>> callback,
                                      @NonNull Throwable t) {
                    if (callback == heartbeatCall) {
                        heartbeatCall = null;
                        Log.w(TAG, "presence HTTP heartbeat failed", t);
                    }
                }
            });
        }
        handler.postDelayed(fallbackHeartbeatRunnable, HTTP_HEARTBEAT_INTERVAL_MS);
    }

    private void sendOfflineHttp() {
        if (appContext == null) {
            return;
        }
        String token = SessionManager.getToken(appContext);
        if (TextUtils.isEmpty(token)) {
            return;
        }
        ApiClient.getPresenceApi(appContext).offline(
                "Bearer " + token,
                new PresenceRequest(DeviceId.get(appContext))).enqueue(
                new Callback<ApiResponse<Void>>() {
                    @Override
                    public void onResponse(@NonNull Call<ApiResponse<Void>> call,
                                           @NonNull retrofit2.Response<ApiResponse<Void>> response) {
                    }

                    @Override
                    public void onFailure(@NonNull Call<ApiResponse<Void>> call,
                                          @NonNull Throwable t) {
                        Log.w(TAG, "presence HTTP offline failed", t);
                    }
                });
    }

    private void handleUnauthorized() {
        unauthorized = true;
        socketOpen = false;
        stopFallbackHeartbeat();
        clearSnapshot();
        for (Listener listener : listeners) {
            listener.onUnauthorized();
        }
    }

    private void disconnectSocket(boolean sendOffline) {
        WebSocket socket = webSocket;
        webSocket = null;
        connecting = false;
        if (socket == null) {
            return;
        }
        if (sendOffline && socket.send("offline")) {
            socket.close(1000, "app background");
        } else {
            socket.cancel();
        }
    }

    private final class SocketListener extends WebSocketListener {

        @Override
        public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
            handler.post(() -> handleOpen(webSocket));
        }

        @Override
        public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
            handler.post(() -> handleMessage(webSocket, text));
        }

        @Override
        public void onClosing(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
            webSocket.close(1000, null);
        }

        @Override
        public void onClosed(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
            handler.post(() -> handleClosed(webSocket));
        }

        @Override
        public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, Response response) {
            handler.post(() -> handleFailure(webSocket, t, response));
        }
    }
}
