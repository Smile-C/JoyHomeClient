package com.example.joyhomeclient.network;

import com.example.joyhomeclient.model.ApiResponse;
import com.example.joyhomeclient.model.CreateInvitationRequest;
import com.example.joyhomeclient.model.FamilyInvitation;
import com.example.joyhomeclient.model.FamilyOverview;
import com.example.joyhomeclient.model.UpdateRelationshipRequest;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

public interface FamilyApi {
    @GET("api/family/me")
    Call<ApiResponse<FamilyOverview>> getMyFamily(@Header("Authorization") String authorization);

    @POST("api/family/invitations")
    Call<ApiResponse<FamilyInvitation>> createInvitation(
            @Header("Authorization") String authorization,
            @Body CreateInvitationRequest request);

    @GET("api/family/invitations/pending")
    Call<ApiResponse<List<FamilyInvitation>>> getPendingInvitations(
            @Header("Authorization") String authorization);

    @POST("api/family/invitations/{code}/accept")
    Call<ApiResponse<Void>> acceptInvitation(@Header("Authorization") String authorization,
                                             @Path("code") String code);

    @PUT("api/family/relationships/{targetUserId}")
    Call<ApiResponse<Void>> updateRelationship(
            @Header("Authorization") String authorization,
            @Path("targetUserId") long targetUserId,
            @Body UpdateRelationshipRequest request);
}
