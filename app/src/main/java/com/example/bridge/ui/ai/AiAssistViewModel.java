package com.example.bridge.ui.ai;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.ai.AiAssistCallback;
import com.example.bridge.ai.AiAssistResult;
import com.example.bridge.ai.AiRepository;
import com.example.bridge.ai.PlaceholderAiRepository;

/**
 * ViewModel backing {@link AiAssistBottomSheet} and delegating all AI requests
 * to the {@link AiRepository} abstraction.
 */
public class AiAssistViewModel extends AndroidViewModel {

    private final AiRepository aiRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<AiAssistResult> result = new MutableLiveData<>();

    public AiAssistViewModel(@NonNull Application application) {
        super(application);
        this.aiRepository = new PlaceholderAiRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<AiAssistResult> getResult() {
        return result;
    }

    public void loadTranslationInsights(
            String sourceText,
            String translatedText,
            String sourceLanguageCode,
            String targetLanguageCode) {
        loading.setValue(true);
        errorMessage.setValue(null);
        result.setValue(null);

        aiRepository.analyzeTranslation(
                sourceText,
                translatedText,
                sourceLanguageCode,
                targetLanguageCode,
                new AiAssistCallback() {
                    @Override
                    public void onSuccess(AiAssistResult aiResult) {
                        loading.postValue(false);
                        result.postValue(aiResult);
                    }

                    @Override
                    public void onError(String message) {
                        loading.postValue(false);
                        errorMessage.postValue(message);
                    }
                }
        );
    }

    public void loadConversationSuggestions(
            String latestMessageText,
            String speakerALangCode,
            String speakerBLangCode) {
        loading.setValue(true);
        errorMessage.setValue(null);
        result.setValue(null);

        aiRepository.suggestConversationReplies(
                latestMessageText,
                speakerALangCode,
                speakerBLangCode,
                new AiAssistCallback() {
                    @Override
                    public void onSuccess(AiAssistResult aiResult) {
                        loading.postValue(false);
                        result.postValue(aiResult);
                    }

                    @Override
                    public void onError(String message) {
                        loading.postValue(false);
                        errorMessage.postValue(message);
                    }
                }
        );
    }
}
