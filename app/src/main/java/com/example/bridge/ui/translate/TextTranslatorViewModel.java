package com.example.bridge.ui.translate;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.repository.TranslationHistoryRepository;
import com.example.bridge.data.repository.TranslationRepository;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

/**
 * ViewModel for TextTranslatorFragment managing translation requests,
 * loading/error UI states, and favorite toggling in Room.
 */
public class TextTranslatorViewModel extends AndroidViewModel {

    private final TranslationRepository translationRepository;
    private final TranslationHistoryRepository historyRepository;

    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final MutableLiveData<TranslationResult> result = new MutableLiveData<>();
    private final MutableLiveData<TranslationError> error = new MutableLiveData<>();
    private final MutableLiveData<Boolean> currentFavorite = new MutableLiveData<>(false);

    private long currentSavedHistoryId = -1L;

    public TextTranslatorViewModel(@NonNull Application application) {
        super(application);
        this.translationRepository = new TranslationRepository(application);
        this.historyRepository = new TranslationHistoryRepository(application);
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getStatusMessage() {
        return statusMessage;
    }

    public LiveData<TranslationResult> getResult() {
        return result;
    }

    public LiveData<TranslationError> getError() {
        return error;
    }

    public LiveData<Boolean> getCurrentFavorite() {
        return currentFavorite;
    }

    public void translate(String text, String sourceCode, String targetCode) {
        loading.setValue(true);
        error.setValue(null);
        statusMessage.setValue("Preparing translation…");
        currentFavorite.setValue(false);
        currentSavedHistoryId = -1L;

        translationRepository.translateAndSave(text, sourceCode, targetCode,
                new TranslationRepository.RepositoryCallback() {
                    @Override
                    public void onStatus(String message) {
                        statusMessage.postValue(message);
                    }

                    @Override
                    public void onTranslated(TranslationResult translationResult, long savedHistoryId) {
                        loading.postValue(false);
                        currentSavedHistoryId = savedHistoryId;
                        result.postValue(translationResult);
                    }

                    @Override
                    public void onError(TranslationError translationError) {
                        loading.postValue(false);
                        error.postValue(translationError);
                    }
                });
    }

    public void toggleFavorite() {
        TranslationResult current = result.getValue();
        if (current == null) {
            return;
        }
        boolean nextFavorite = !Boolean.TRUE.equals(currentFavorite.getValue());
        currentFavorite.setValue(nextFavorite);

        if (currentSavedHistoryId > 0) {
            translationRepository.toggleFavorite(currentSavedHistoryId, nextFavorite);
        } else if (nextFavorite) {
            // If history auto-save is off, still allow explicit starring into Room
            TranslationHistoryEntity entity = new TranslationHistoryEntity(
                    current.getSourceText(),
                    current.getTranslatedText(),
                    current.getResolvedSourceCode(),
                    current.getTargetCode(),
                    current.getEngineUsed(),
                    System.currentTimeMillis(),
                    true
            );
            historyRepository.insert(entity, rowId -> currentSavedHistoryId = rowId);
        }
    }

    public void clearOutput() {
        result.setValue(null);
        error.setValue(null);
        currentFavorite.setValue(false);
        currentSavedHistoryId = -1L;
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        translationRepository.release();
    }
}
