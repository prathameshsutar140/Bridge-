package com.example.bridge.ui.voice;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.repository.TranslationRepository;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

/**
 * ViewModel for Voice Translator coordinating live speech transcript state,
 * ML Kit translation execution, error handling, and favorite toggling.
 */
public class VoiceTranslatorViewModel extends AndroidViewModel {

    public enum VoiceState {
        IDLE,
        LISTENING,
        TRANSLATING,
        SUCCESS,
        ERROR
    }

    private final TranslationRepository repository;
    private final BridgePreferences preferences;

    private final MutableLiveData<VoiceState> voiceState = new MutableLiveData<>(VoiceState.IDLE);
    private final MutableLiveData<String> transcript = new MutableLiveData<>("");
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final MutableLiveData<TranslationResult> result = new MutableLiveData<>();
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<Boolean> currentFavorite = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> autoSpeak = new MutableLiveData<>();

    private long currentHistoryId = -1L;

    public VoiceTranslatorViewModel(@NonNull Application application) {
        super(application);
        this.repository = new TranslationRepository(application);
        this.preferences = new BridgePreferences(application);
        this.autoSpeak.setValue(preferences.isAutoSpeakVoiceResult());
    }

    public LiveData<VoiceState> getVoiceState() {
        return voiceState;
    }

    public LiveData<String> getTranscript() {
        return transcript;
    }

    public LiveData<String> getStatusMessage() {
        return statusMessage;
    }

    public LiveData<TranslationResult> getResult() {
        return result;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<Boolean> getCurrentFavorite() {
        return currentFavorite;
    }

    public LiveData<Boolean> getAutoSpeak() {
        return autoSpeak;
    }

    public void setAutoSpeak(boolean enabled) {
        preferences.setAutoSpeakVoiceResult(enabled);
        autoSpeak.setValue(enabled);
    }

    public void onListeningStarted(String message) {
        voiceState.setValue(VoiceState.LISTENING);
        statusMessage.setValue(message);
        errorMessage.setValue(null);
    }

    public void onPartialTranscript(String partial) {
        transcript.setValue(partial);
    }

    public void onListeningStopped() {
        if (voiceState.getValue() == VoiceState.LISTENING) {
            voiceState.setValue(VoiceState.IDLE);
        }
    }

    public void onSpeechError(String error) {
        voiceState.setValue(VoiceState.ERROR);
        errorMessage.setValue(error);
    }

    public void translateSpokenText(String inputText, String sourceCode, String targetCode) {
        String trimmed = inputText != null ? inputText.trim() : "";
        if (trimmed.isEmpty()) {
            voiceState.setValue(VoiceState.ERROR);
            errorMessage.setValue("Speak or enter some text first before translating.");
            return;
        }

        transcript.setValue(trimmed);
        voiceState.setValue(VoiceState.TRANSLATING);
        errorMessage.setValue(null);

        repository.translateAndSave(trimmed, sourceCode, targetCode, new TranslationRepository.RepositoryCallback() {
            @Override
            public void onStatus(String message) {
                statusMessage.postValue(message);
            }

            @Override
            public void onTranslated(TranslationResult translationResult, long savedHistoryId) {
                currentHistoryId = savedHistoryId;
                currentFavorite.postValue(false);
                result.postValue(translationResult);
                voiceState.postValue(VoiceState.SUCCESS);
            }

            @Override
            public void onError(TranslationError error) {
                errorMessage.postValue(error.getMessage());
                voiceState.postValue(VoiceState.ERROR);
            }
        });
    }

    public void toggleFavorite() {
        if (currentHistoryId <= 0) {
            return;
        }
        boolean next = !Boolean.TRUE.equals(currentFavorite.getValue());
        currentFavorite.setValue(next);
        repository.toggleFavorite(currentHistoryId, next);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.release();
    }
}
