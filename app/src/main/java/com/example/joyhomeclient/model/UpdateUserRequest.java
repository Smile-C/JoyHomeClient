package com.example.joyhomeclient.model;

/**
 * 对应 PUT /api/users/me 的请求体：整体覆盖当前登录成员的资料。
 * 可选字段传 null 或空串表示清除；Gson 默认不序列化 null 字段，服务端同样按 null 处理。
 */
public class UpdateUserRequest {

    private final String name;
    private final int gender;
    private final String avatar;
    private final String birthTime;
    private final String relation;
    private final String remark;

    public UpdateUserRequest(String name, int gender, String avatar,
                             String birthTime, String relation, String remark) {
        this.name = name;
        this.gender = gender;
        this.avatar = avatar;
        this.birthTime = birthTime;
        this.relation = relation;
        this.remark = remark;
    }
}
