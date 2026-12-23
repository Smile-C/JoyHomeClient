package com.example.joyhomeclient.network;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.User;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.GET;

public interface UserApi {

    @GET("api/users")
    Call<ApiResponse<List<User>>> getUsers();
}
