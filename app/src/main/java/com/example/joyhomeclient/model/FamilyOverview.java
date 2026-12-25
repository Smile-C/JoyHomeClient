package com.example.joyhomeclient.model;

import java.util.List;

public class FamilyOverview {
    private long familyId;
    private long currentUserId;
    private String name;
    private String role;
    private List<FamilyMember> members;
    private List<FamilyRelationship> relationships;

    public long getFamilyId() { return familyId; }
    public long getCurrentUserId() { return currentUserId; }
    public String getName() { return name; }
    public String getRole() { return role; }
    public List<FamilyMember> getMembers() { return members; }
    public List<FamilyRelationship> getRelationships() { return relationships; }
}
