package com.example.joyhomeclient.model;

import java.io.Serializable;

/** 家庭空间成员及其相对当前用户的关系。 */
public class FamilyMember implements Serializable {
    private long userId;
    private String name;
    private int gender;
    private String phone;
    private String avatar;
    private String relation;
    private String role;
    private String membershipStatus;

    public long getUserId() { return userId; }
    public String getName() { return name; }
    public int getGender() { return gender; }
    public String getPhone() { return phone; }
    public String getAvatar() { return avatar; }
    public String getRelation() { return relation; }
    public String getRole() { return role; }
    public String getMembershipStatus() { return membershipStatus; }
}
