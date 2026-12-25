package com.example.joyhomeclient.model;

public class CreateInvitationRequest {
    /** 从邀请人角度描述：对方是我的父亲、母亲、姐姐等。 */
    private final String relationToInviter;

    public CreateInvitationRequest(String relationToInviter) {
        this.relationToInviter = relationToInviter;
    }
}
