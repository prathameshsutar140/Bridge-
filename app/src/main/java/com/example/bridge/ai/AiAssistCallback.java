package com.example.bridge.ai;

/**
 * Callback interface for asynchronous AI Assist requests.
 */
public interface AiAssistCallback {
    void onSuccess(AiAssistResult result);

    void onError(String errorMessage);
}
