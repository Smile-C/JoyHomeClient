package com.example.joyhomeclient.model;

import java.io.Serializable;

/** 族谱关系图中的一条有向关系。 */
public class FamilyRelationship implements Serializable {
    private long fromUserId;
    private long toUserId;
    private String relationCode;
    private String relationLabel;

    public long getFromUserId() { return fromUserId; }
    public long getToUserId() { return toUserId; }
    public String getRelationCode() { return relationCode; }
    public String getRelationLabel() { return relationLabel; }
}
