package com.example.joyhomeclient;

import android.app.Application;

import com.example.joyhomeclient.data.PresenceManager;

public class JoyHomeApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        PresenceManager.get().install(this);
    }
}
