package com.example.bridge.data.preferences;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import com.example.bridge.data.registry.LanguageRegistry;

/**
 * Manages lightweight user preferences in SharedPreferences for Phase 1
 * (theme mode, onboarding state, default languages, and accessibility font scale).
 */
public class BridgePreferences {

    private static final String PREFS_NAME = "bridge_preferences";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";
    private static final String KEY_LANGUAGE_SETUP_DONE = "language_setup_done";
    private static final String KEY_SOURCE_LANG = "source_language_code";
    private static final String KEY_TARGET_LANG = "target_language_code";
    private static final String KEY_FONT_SCALE = "accessibility_font_scale";
    private static final String KEY_SAVE_HISTORY = "save_history_enabled";
    private static final String KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads";
    private static final String KEY_SAVE_CONVERSATION_HISTORY = "save_conversation_history";
    private static final String KEY_AUTO_SPEAK_VOICE = "auto_speak_voice_result";
    private static final String KEY_AI_ASSIST_ENABLED = "ai_assist_enabled";
    private static final String KEY_AUTO_CLOUD_SYNC = "auto_cloud_sync_enabled";
    private static final String KEY_LAST_CLOUD_SYNC_MS = "last_cloud_sync_ms";
    private static final String KEY_LAST_CLOUD_SYNC_STATUS = "last_cloud_sync_status";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_LIGHT = 2;

    public static final float FONT_SCALE_STANDARD = 1.0f;
    public static final float FONT_SCALE_LARGE = 1.15f;
    public static final float FONT_SCALE_EXTRA_LARGE = 1.3f;

    private final SharedPreferences prefs;

    public BridgePreferences(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_DARK);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
        applyThemeMode(mode);
    }

    public static void applyThemeMode(int mode) {
        switch (mode) {
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_SYSTEM:
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public boolean isOnboardingDone() {
        return prefs.getBoolean(KEY_ONBOARDING_DONE, false);
    }

    public void setOnboardingDone(boolean done) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply();
    }

    public boolean isLanguageSetupDone() {
        return prefs.getBoolean(KEY_LANGUAGE_SETUP_DONE, false);
    }

    public void setLanguageSetupDone(boolean done) {
        prefs.edit().putBoolean(KEY_LANGUAGE_SETUP_DONE, done).apply();
    }

    public String getSourceLanguageCode() {
        return prefs.getString(KEY_SOURCE_LANG, LanguageRegistry.DEFAULT_SOURCE_CODE);
    }

    public void setSourceLanguageCode(String code) {
        prefs.edit().putString(KEY_SOURCE_LANG, code).apply();
    }

    public String getTargetLanguageCode() {
        return prefs.getString(KEY_TARGET_LANG, LanguageRegistry.DEFAULT_TARGET_CODE);
    }

    public void setTargetLanguageCode(String code) {
        if (!LanguageRegistry.AUTO_CODE.equals(code)) {
            prefs.edit().putString(KEY_TARGET_LANG, code).apply();
        }
    }

    /**
     * Swaps source and target language codes.
     *
     * @return true if swap succeeded, false if source was Auto-Detect (cannot become target).
     */
    public boolean swapLanguages() {
        String currentSource = getSourceLanguageCode();
        String currentTarget = getTargetLanguageCode();
        if (LanguageRegistry.AUTO_CODE.equals(currentSource)) {
            return false;
        }
        prefs.edit()
                .putString(KEY_SOURCE_LANG, currentTarget)
                .putString(KEY_TARGET_LANG, currentSource)
                .apply();
        return true;
    }

    public float getFontScale() {
        return prefs.getFloat(KEY_FONT_SCALE, FONT_SCALE_STANDARD);
    }

    public void setFontScale(float scale) {
        prefs.edit().putFloat(KEY_FONT_SCALE, scale).apply();
    }

    public boolean isSaveHistoryEnabled() {
        return prefs.getBoolean(KEY_SAVE_HISTORY, true);
    }

    public void setSaveHistoryEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SAVE_HISTORY, enabled).apply();
    }

    public boolean isWifiOnlyDownloads() {
        return prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true);
    }

    public void setWifiOnlyDownloads(boolean wifiOnly) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, wifiOnly).apply();
    }

    public boolean isSaveConversationHistory() {
        return prefs.getBoolean(KEY_SAVE_CONVERSATION_HISTORY, false);
    }

    public void setSaveConversationHistory(boolean enabled) {
        prefs.edit().putBoolean(KEY_SAVE_CONVERSATION_HISTORY, enabled).apply();
    }

    public boolean isAutoSpeakVoiceResult() {
        return prefs.getBoolean(KEY_AUTO_SPEAK_VOICE, true);
    }

    public void setAutoSpeakVoiceResult(boolean autoSpeak) {
        prefs.edit().putBoolean(KEY_AUTO_SPEAK_VOICE, autoSpeak).apply();
    }

    public boolean isAiAssistEnabled() {
        return prefs.getBoolean(KEY_AI_ASSIST_ENABLED, true);
    }

    public void setAiAssistEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AI_ASSIST_ENABLED, enabled).apply();
    }

    public boolean isAutoCloudSyncEnabled() {
        return prefs.getBoolean(KEY_AUTO_CLOUD_SYNC, true);
    }

    public void setAutoCloudSyncEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_CLOUD_SYNC, enabled).apply();
    }

    public long getLastCloudSyncMillis() {
        return prefs.getLong(KEY_LAST_CLOUD_SYNC_MS, 0L);
    }

    public void setLastCloudSyncMillis(long millis) {
        prefs.edit().putLong(KEY_LAST_CLOUD_SYNC_MS, millis).apply();
    }

    public String getLastCloudSyncStatus() {
        return prefs.getString(KEY_LAST_CLOUD_SYNC_STATUS, "");
    }

    public void setLastCloudSyncStatus(String status) {
        prefs.edit().putString(KEY_LAST_CLOUD_SYNC_STATUS, status != null ? status : "").apply();
    }
}
