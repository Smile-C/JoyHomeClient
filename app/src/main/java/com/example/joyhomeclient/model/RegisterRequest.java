package com.example.joyhomeclient.model;

public class RegisterRequest {

    private final String name;
    private final int gender;
    private final String phone;
    private final String password;
    private final String inviteCode;

    public RegisterRequest(String name, int gender, String phone, String password) {
        this(name, gender, phone, password, null);
    }

    public RegisterRequest(String name, int gender, String phone, String password,
                           String inviteCode) {
        this.name = name;
        this.gender = gender;
        this.phone = phone;
        this.password = password;
        this.inviteCode = inviteCode;
    }
}
