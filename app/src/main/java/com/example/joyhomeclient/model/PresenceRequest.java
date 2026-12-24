package com.example.joyhomeclient.model;

/** 在线心跳 / 主动下线请求。 */
public class PresenceRequest {

    private final String deviceId;

    public PresenceRequest(String deviceId) {
        this.deviceId = deviceId;
    }

    public String getDeviceId() {
        return deviceId;
    }
}
