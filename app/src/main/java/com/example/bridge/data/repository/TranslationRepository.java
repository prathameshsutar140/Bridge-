package com.example.bridge.data.repository;

import android.content.Context;

import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.translator.MlKitTranslationEngine;
import com.example.bridge.translator.TranslationCallback;
import com.example.bridge.translator.TranslationEngine;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

/**
 * Coordinates translation engine execution and optional persistence into Room history.
 */
public class TranslationRepository {

    public interface RepositoryCallback {
        void onStatus(String message);

        void onTranslated(TranslationResult result, long savedHistoryId);

        void onError(TranslationError error);
    }

    private final TranslationEngine translationEngine;
    private final TranslationHistoryRepository historyRepository;
    private final BridgePreferences preferences;

    public TranslationRepository(Context context) {
        this.translationEngine = new MlKitTranslationEngine(context);
        this.historyRepository = new TranslationHistoryRepository(context);
        this.preferences = new BridgePreferences(context);
    }

    public void translateAndSave(
            String text,
            String sourceCode,
            String targetCode,
            RepositoryCallback callback) {
        translationEngine.translate(text, sourceCode, targetCode, true, new TranslationCallback() {
            @Override
            public void onStatusUpdate(String statusMessage) {
                callback.onStatus(statusMessage);
            }

            @Override
            public void onSuccess(TranslationResult result) {
                if (!preferences.isSaveHistoryEnabled()) {
                    callback.onTranslated(result, -1L);
                    return;
                }
                TranslationHistoryEntity entity = new TranslationHistoryEntity(
                        result.getSourceText(),
                        result.getTranslatedText(),
                        result.getResolvedSourceCode(),
                        result.getTargetCode(),
                        result.getEngineUsed(),
                        System.currentTimeMillis(),
                        false
                );
                historyRepository.insert(entity, rowId -> callback.onTranslated(result, rowId));
            }

            @Override
            public void onError(TranslationError error) {
                callback.onError(error);
            }
        });
    }

    public void toggleFavorite(long historyId, boolean isFavorite) {
        if (historyId > 0) {
            historyRepository.updateFavorite(historyId, isFavorite);
        }
    }

    public void release() {
        translationEngine.release();
    }
}
