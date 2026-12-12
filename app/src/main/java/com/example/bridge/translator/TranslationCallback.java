package com.example.bridge.translator;

/**
 * Asynchronous callback interface for Java translation operations.
 */
public interface TranslationCallback {
    void onStatusUpdate(String statusMessage);

    void onSuccess(TranslationResult result);

    void onError(TranslationError error);
}
