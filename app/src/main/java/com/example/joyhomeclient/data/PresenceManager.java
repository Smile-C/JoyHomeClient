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

import com.example.joyhomeclient.model.PresenceSnapshot;
import com.example.joyhomeclient.network.ApiClient;
import com.google.gson.Gson;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * 在线状态管理：App 在前台且已登录时保持 WebSocket 长连接。
 *
 * <p>连接建立即在线，连接关闭即离线；服务端在线集合变化后会立即推送，
 * 客户端每 2 秒发送一次 ping，服务端 4 秒收不到 ping 会判定异常断开。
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

    private static final Gson GSON = new Gson();

    private static final PresenceManager INSTANCE = new PresenceManager();

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable pingRunnable = this::sendPing;

    private final Runnable reconnectRunnable = this::connect;

    private final Runnable backgroundRunnable = this::confirmBackground;

    private Context appContext;

    private Listener listener;

    private Set<Long> onlineUserIds = Collections.emptySet();

    private boolean hasSnapshot;

    private boolean tracking;

    private boolean foreground;

    private int startedActivities;

    private WebSocket webSocket;

    private boolean connecting;

    private int reconnectAttempt;

    private boolean unauthorized;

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

    /** 页面注册回调；注册时会立即收到最近一次在线快照。 */
    public void setListener(Listener newListener) {
        listener = newListener;
        if (newListener != null && hasSnapshot) {
            newListener.onPresenceChanged(onlineUserIds);
        }
    }

    public void clearListener(Listener oldListener) {
        if (listener == oldListener) {
            listener = null;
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
        connect();
    }

    /** 退出登录时调用：断开长连接并清空在线数据。 */
    public void onLogout(Context context) {
        if (appContext == null) {
            appContext = context.getApplicationContext();
        }
        handler.removeCallbacks(reconnectRunnable);
        stopPing();
        disconnectSocket(true);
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
        stopPing();
        scheduleReconnect();
    }

    private void handleFailure(WebSocket socket, Throwable error, Response response) {
        if (socket != webSocket) {
            return;
        }
        webSocket = null;
        connecting = false;
        stopPing();
        if (response != null && response.code() == 401) {
            unauthorized = true;
            hasSnapshot = false;
            onlineUserIds = Collections.emptySet();
            if (listener != null) {
                listener.onUnauthorized();
            }
            return;
        }
        Log.w(TAG, "presence socket failed", error);
        scheduleReconnect();
    }

    private void handleSnapshot(PresenceSnapshot snapshot) {
        Set<Long> updated = Collections.emptySet();
        if (snapshot.getOnlineUserIds() != null && !snapshot.getOnlineUserIds().isEmpty()) {
            updated = Collections.unmodifiableSet(new HashSet<>(snapshot.getOnlineUserIds()));
        }
        boolean changed = !hasSnapshot || !updated.equals(onlineUserIds);
        hasSnapshot = true;
        onlineUserIds = updated;
        if (changed) {
            notifyPresenceChanged();
        }
    }

    private void notifyPresenceChanged() {
        if (listener != null) {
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
        stopPing();
        disconnectSocket(true);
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
