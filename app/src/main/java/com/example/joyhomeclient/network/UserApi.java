package com.example.joyhomeclient.network;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.UpdateUserRequest;
import com.example.joyhomeclient.model.User;

import java.util.List;

import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;
import retrofit2.http.PUT;

public interface UserApi {

    @GET("api/users")
    Call<ApiResponse<List<User>>> getUsers(@Header("Authorization") String authorization);

    /** 修改当前登录成员资料（整体覆盖），authorization 形如 "Bearer <token>"。 */
    @PUT("api/users/me")
    Call<ApiResponse<User>> updateMe(@Header("Authorization") String authorization,
                                     @Body UpdateUserRequest request);

    /** 上传头像图片，服务端保存文件并返回生成的头像地址。 */
    @Multipart
    @POST("api/users/me/avatar")
    Call<ApiResponse<String>> uploadAvatar(@Header("Authorization") String authorization,
                                           @Part MultipartBody.Part file);
}
