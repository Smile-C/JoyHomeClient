package com.example.joyhomeclient.model;

/**
 * 与 /api/users 返回结果中的成员对象一一对应。
 */
public class User {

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
