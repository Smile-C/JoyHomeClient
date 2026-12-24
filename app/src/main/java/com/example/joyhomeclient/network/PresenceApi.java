package com.example.joyhomeclient.network;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.PresenceRequest;
import com.example.joyhomeclient.model.PresenceSnapshot;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Header;
import retrofit2.http.POST;

/** WebSocket 不可用时的在线状态 HTTP 兜底接口。 */
public interface PresenceApi {

    @POST("api/presence/heartbeat")
    Call<ApiResponse<PresenceSnapshot>> heartbeat(
            @Header("Authorization") String authorization,
            @Body PresenceRequest request);

    @POST("api/presence/offline")
    Call<ApiResponse<Void>> offline(
            @Header("Authorization") String authorization,
            @Body PresenceRequest request);
}
