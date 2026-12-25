package com.example.joyhomeclient.model;

import java.io.Serializable;

/**
 * 与 /api/users 返回结果中的成员对象一一对应。
 * 实现 Serializable 以便在编辑资料页与“我的”页之间通过 Intent 传递。
 */
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String name;
    private int gender;
    private String phone;
    private String avatar;
    private String relation;
    private String remark;
    private String birthTime;
    private String createTime;
    private String updateTime;

    public static User createCached(String name, int gender, String phone) {
        User user = new User();
        user.name = name;
        user.gender = gender;
        user.phone = phone;
        return user;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getGender() {
        return gender;
    }

    public String getPhone() {
        return phone;
    }

    public String getAvatar() {
        return avatar;
    }

    public String getRelation() {
        return relation;
    }

    public String getRemark() {
        return remark;
    }

    public String getBirthTime() {
        return birthTime;
    }

    public String getCreateTime() {
        return createTime;
    }

    public String getUpdateTime() {
        return updateTime;
    }
}
