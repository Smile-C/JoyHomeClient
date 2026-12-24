package com.example.joyhomeclient.network;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.LoginRequest;
import com.example.joyhomeclient.model.IpLocation;
import com.example.joyhomeclient.model.RegisterRequest;
import com.example.joyhomeclient.model.User;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;

public interface AuthApi {

    /** 注册成功仅返回成功状态，data 为 null。 */
    @POST("api/auth/register")
    Call<ApiResponse<Void>> register(@Body RegisterRequest request);

    /** 登录成功时 data 为 JWT token 字符串。 */
    @POST("api/auth/login")
    Call<ApiResponse<String>> login(@Body LoginRequest request);

    /** 获取当前登录用户资料，authorization 形如 "Bearer <token>"。 */
    @GET("api/auth/me")
    Call<ApiResponse<User>> getCurrentUser(@Header("Authorization") String authorization);

    /** 获取当前设备的 IP 属地。 */
    @GET("api/auth/ip-location")
    Call<ApiResponse<IpLocation>> getIpLocation(@Header("Authorization") String authorization);

    /** 退出登录：使当前账号所有已签发的 token 失效。 */
    @POST("api/auth/logout")
    Call<ApiResponse<Void>> logout(@Header("Authorization") String authorization);
}
