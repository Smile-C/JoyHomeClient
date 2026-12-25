package com.example.joyhomeclient.network;

import android.content.Context;

import com.example.joyhomeclient.data.ServerConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private static final Object LOCK = new Object();

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(new HttpLoggingInterceptor()
                    .setLevel(HttpLoggingInterceptor.Level.BASIC))
            .build();

    /** WebSocket 长连接：禁用读超时（长连接不能按普通请求超时断开），并每 5 秒发一次协议层 ping。 */
    private static final OkHttpClient WEB_SOCKET_CLIENT = HTTP_CLIENT.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(5, TimeUnit.SECONDS)
            .build();

    private static String cachedBaseUrl;
    private static Retrofit retrofit;
    private static UserApi userApi;
    private static AuthApi authApi;
    private static PresenceApi presenceApi;
    private static FamilyApi familyApi;

    private ApiClient() {
    }

    public static UserApi getUserApi(Context context) {
        ensureRetrofit(context);
        synchronized (LOCK) {
            return userApi;
        }
    }

    public static AuthApi getAuthApi(Context context) {
        ensureRetrofit(context);
        synchronized (LOCK) {
            return authApi;
        }
    }

    public static PresenceApi getPresenceApi(Context context) {
        ensureRetrofit(context);
        synchronized (LOCK) {
            return presenceApi;
        }
    }

    public static FamilyApi getFamilyApi(Context context) {
        ensureRetrofit(context);
        synchronized (LOCK) {
            return familyApi;
        }
    }

    public static OkHttpClient getWebSocketClient() {
        return WEB_SOCKET_CLIENT;
    }

    /** 服务器地址变化时重建 Retrofit，使新地址立即生效。 */
    private static void ensureRetrofit(Context context) {
        String baseUrl = ServerConfig.getBaseUrl(context.getApplicationContext());
        synchronized (LOCK) {
            if (retrofit != null && baseUrl.equals(cachedBaseUrl)) {
                return;
            }
            Retrofit built = new Retrofit.Builder()
                    .baseUrl(baseUrl)
                    .client(HTTP_CLIENT)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
            retrofit = built;
            cachedBaseUrl = baseUrl;
            userApi = built.create(UserApi.class);
            authApi = built.create(AuthApi.class);
            presenceApi = built.create(PresenceApi.class);
            familyApi = built.create(FamilyApi.class);
        }
    }
}
