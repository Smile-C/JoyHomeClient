package com.example.joyhomeclient.data;

/**
 * 成员资料变更的进程内通知：编辑资料保存成功后递增版本号，
 * 其他页面切回前台时对比版本号决定是否需要重新拉取列表，避免每次切页都请求网络。
 */
public final class ProfileEvents {

    private static int version;

    private ProfileEvents() {
    }

    public static synchronized int version() {
        return version;
    }

    public static synchronized void notifyChanged() {
        version++;
    }
}
