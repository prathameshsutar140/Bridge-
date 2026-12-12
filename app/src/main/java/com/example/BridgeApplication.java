package com.example;

import android.app.Application;

import com.example.bridge.data.preferences.BridgePreferences;

/**
 * Application entry point for BRIDGE.
 * Applies the user's saved theme preference (Dark, Light, or System Default) on startup.
 */
public class BridgeApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        BridgePreferences preferences = new BridgePreferences(this);
        BridgePreferences.applyThemeMode(preferences.getThemeMode());
    }
}
