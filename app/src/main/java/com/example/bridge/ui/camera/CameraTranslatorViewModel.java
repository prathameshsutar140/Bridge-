package com.example.bridge.ui.camera;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.R;
import com.example.bridge.data.repository.TranslationRepository;
import com.example.bridge.ocr.ImageQualityAnalyzer;
import com.example.bridge.ocr.MlKitOcrRecognizer;
import com.example.bridge.ocr.OcrScriptMapper;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

/**
 * ViewModel for Camera & Photo Translator coordinating ML Kit OCR extraction,
 * image quality warnings, editable text translation, and Room history/favorite saving.
 */
public class CameraTranslatorViewModel extends AndroidViewModel {

    private final MlKitOcrRecognizer ocrRecognizer;
    private final TranslationRepository translationRepository;

    private final MutableLiveData<Uri> selectedImageUri = new MutableLiveData<>();
    private final MutableLiveData<String> extractedText = new MutableLiveData<>("");
    private final MutableLiveData<String> ocrScriptLabel = new MutableLiveData<>("Latin OCR");
    private final MutableLiveData<String> qualityWarning = new MutableLiveData<>();
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();
    private final MutableLiveData<TranslationResult> result = new MutableLiveData<>();
    private final MutableLiveData<Boolean> currentFavorite = new MutableLiveData<>(false);

    private long currentHistoryId = -1L;

    public CameraTranslatorViewModel(@NonNull Application application) {
        super(application);
        this.ocrRecognizer = new MlKitOcrRecognizer(application);
        this.translationRepository = new TranslationRepository(application);
    }

    public LiveData<Uri> getSelectedImageUri() {
        return selectedImageUri;
    }

    public LiveData<String> getExtractedText() {
        return extractedText;
    }

    public LiveData<String> getOcrScriptLabel() {
        return ocrScriptLabel;
    }

    public LiveData<String> getQualityWarning() {
        return qualityWarning;
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getStatusMessage() {
        return statusMessage;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<TranslationResult> getResult() {
        return result;
    }

    public LiveData<Boolean> getCurrentFavorite() {
        return currentFavorite;
    }

    public void updateScriptBadge(String sourceCode) {
        ocrScriptLabel.setValue(OcrScriptMapper.resolveScript(sourceCode).getDisplayLabel());
    }

    public void processImageUri(Uri uri, String sourceCode, String targetCode) {
        if (uri == null) {
            return;
        }
        selectedImageUri.setValue(uri);
        loading.setValue(true);
        statusMessage.setValue(getApplication().getString(R.string.camera_ocr_scanning));
        errorMessage.setValue(null);
        qualityWarning.setValue(null);
        result.setValue(null);

        ocrRecognizer.recognizeFromUri(uri, sourceCode, new MlKitOcrRecognizer.OcrCallback() {
            @Override
            public void onSuccess(
                    String text,
                    String scriptLabel,
                    ImageQualityAnalyzer.QualityReport qualityReport) {
                ocrScriptLabel.postValue(scriptLabel);
                extractedText.postValue(text);

                if (qualityReport != null && qualityReport.isPoorQuality()) {
                    qualityWarning.postValue(qualityReport.getWarningMessage());
                } else if (text.isEmpty()) {
                    qualityWarning.postValue(
                            getApplication().getString(R.string.camera_ocr_no_text));
                }

                if (text.isEmpty()) {
                    loading.postValue(false);
                    return;
                }

                translateExtractedText(text, sourceCode, targetCode);
            }

            @Override
            public void onError(
                    String error,
                    ImageQualityAnalyzer.QualityReport qualityReport) {
                loading.postValue(false);
                if (qualityReport != null && qualityReport.isPoorQuality()) {
                    qualityWarning.postValue(qualityReport.getWarningMessage());
                }
                errorMessage.postValue(error);
            }
        });
    }

    public void translateExtractedText(String text, String sourceCode, String targetCode) {
        String trimmed = text != null ? text.trim() : "";
        if (trimmed.isEmpty()) {
            loading.setValue(false);
            errorMessage.setValue("Extract or enter some text before translating.");
            return;
        }

        extractedText.postValue(trimmed);
        loading.postValue(true);
        errorMessage.postValue(null);

        translationRepository.translateAndSave(
                trimmed,
                sourceCode,
                targetCode,
                new TranslationRepository.RepositoryCallback() {
                    @Override
                    public void onStatus(String message) {
                        statusMessage.postValue(message);
                    }

                    @Override
                    public void onTranslated(TranslationResult translationResult, long savedHistoryId) {
                        currentHistoryId = savedHistoryId;
                        currentFavorite.postValue(false);
                        result.postValue(translationResult);
                        loading.postValue(false);
                    }

                    @Override
                    public void onError(TranslationError error) {
                        loading.postValue(false);
                        errorMessage.postValue(error.getMessage());
                    }
                }
        );
    }

    public void clearSelectedImage() {
        selectedImageUri.setValue(null);
        qualityWarning.setValue(null);
        errorMessage.setValue(null);
    }

    public void toggleFavorite() {
        if (currentHistoryId <= 0) {
            return;
        }
        boolean next = !Boolean.TRUE.equals(currentFavorite.getValue());
        currentFavorite.setValue(next);
        translationRepository.toggleFavorite(currentHistoryId, next);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        ocrRecognizer.release();
        translationRepository.release();
    }
}
