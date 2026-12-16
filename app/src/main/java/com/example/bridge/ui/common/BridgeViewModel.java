package com.example.bridge.ui.common;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.cloud.CloudSyncRepository;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;

/**
 * Shared ViewModel holding active language selection, theme mode, font scale,
 * and live connectivity status across BRIDGE screens.
 */
public class BridgeViewModel extends AndroidViewModel {

    private final BridgePreferences preferences;
    private final CloudSyncRepository cloudSyncRepository;

    private final MutableLiveData<String> sourceLanguageCode = new MutableLiveData<>();
    private final MutableLiveData<String> targetLanguageCode = new MutableLiveData<>();
    private final MutableLiveData<Integer> themeMode = new MutableLiveData<>();
    private final MutableLiveData<Float> fontScale = new MutableLiveData<>();
    private final MutableLiveData<Boolean> onlineStatus = new MutableLiveData<>();

    public BridgeViewModel(@NonNull Application application) {
        super(application);
        this.preferences = new BridgePreferences(application);
        this.cloudSyncRepository = new CloudSyncRepository(application);
        loadInitialState();
    }

    private void loadInitialState() {
        sourceLanguageCode.setValue(preferences.getSourceLanguageCode());
        targetLanguageCode.setValue(preferences.getTargetLanguageCode());
        themeMode.setValue(preferences.getThemeMode());
        fontScale.setValue(preferences.getFontScale());
        refreshConnectivity();
    }

    public void refreshConnectivity() {
        onlineStatus.setValue(NetworkUtils.isOnline(getApplication()));
    }

    public LiveData<String> getSourceLanguageCode() {
        return sourceLanguageCode;
    }

    public LiveData<String> getTargetLanguageCode() {
        return targetLanguageCode;
    }

    public LiveData<Integer> getThemeMode() {
        return themeMode;
    }

    public LiveData<Float> getFontScale() {
        return fontScale;
    }

    public LiveData<Boolean> getOnlineStatus() {
        return onlineStatus;
    }

    public LanguageItem getSourceLanguage() {
        return LanguageRegistry.getByCode(sourceLanguageCode.getValue());
    }

    public LanguageItem getTargetLanguage() {
        return LanguageRegistry.getByCode(targetLanguageCode.getValue());
    }

    public void setSourceLanguage(String code) {
        // Avoid setting source and target to the exact same non-auto language
        String currentTarget = targetLanguageCode.getValue();
        if (!LanguageRegistry.AUTO_CODE.equals(code) && code.equals(currentTarget)) {
            String previousSource = sourceLanguageCode.getValue();
            if (previousSource != null && !LanguageRegistry.AUTO_CODE.equals(previousSource)) {
                preferences.setTargetLanguageCode(previousSource);
                targetLanguageCode.setValue(previousSource);
            }
        }
        preferences.setSourceLanguageCode(code);
        sourceLanguageCode.setValue(code);
        cloudSyncRepository.syncPreferencesIfSignedIn();
    }

    public void setTargetLanguage(String code) {
        if (LanguageRegistry.AUTO_CODE.equals(code)) {
            return;
        }
        String currentSource = sourceLanguageCode.getValue();
        if (code.equals(currentSource)) {
            String previousTarget = targetLanguageCode.getValue();
            if (previousTarget != null) {
                preferences.setSourceLanguageCode(previousTarget);
                sourceLanguageCode.setValue(previousTarget);
            }
        }
        preferences.setTargetLanguageCode(code);
        targetLanguageCode.setValue(code);
        cloudSyncRepository.syncPreferencesIfSignedIn();
    }

    public boolean swapLanguages() {
        boolean swapped = preferences.swapLanguages();
        if (swapped) {
            sourceLanguageCode.setValue(preferences.getSourceLanguageCode());
            targetLanguageCode.setValue(preferences.getTargetLanguageCode());
            cloudSyncRepository.syncPreferencesIfSignedIn();
        }
        return swapped;
    }

    public void setThemeMode(int mode) {
        preferences.setThemeMode(mode);
        themeMode.setValue(mode);
        cloudSyncRepository.syncPreferencesIfSignedIn();
    }

    public void setFontScale(float scale) {
        preferences.setFontScale(scale);
        fontScale.setValue(scale);
        cloudSyncRepository.syncPreferencesIfSignedIn();
    }

    public boolean isOnboardingDone() {
        return preferences.isOnboardingDone();
    }

    public void markOnboardingDone() {
        preferences.setOnboardingDone(true);
    }

    public boolean isLanguageSetupDone() {
        return preferences.isLanguageSetupDone();
    }

    public void markLanguageSetupDone() {
        preferences.setLanguageSetupDone(true);
    }

    public void resetOnboardingForReplay() {
        preferences.setOnboardingDone(false);
    }
}
