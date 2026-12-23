package com.example.joyhomeclient.model;

import java.util.List;

/**
 * 心跳响应：当前在线成员及服务端判定的超时秒数。
 */
public class PresenceSnapshot {

    private List<Long> onlineUserIds;
    private long timeoutSeconds;

    public List<Long> getOnlineUserIds() {
        return onlineUserIds;
    }

    public long getTimeoutSeconds() {
        return timeoutSeconds;
    }
}
