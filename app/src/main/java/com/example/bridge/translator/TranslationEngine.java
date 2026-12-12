package com.example.bridge.translator;

/**
 * Common interface implemented by all BRIDGE translation engines
 * (Offline ML Kit, Online Cloud/Gemini in later phases).
 */
public interface TranslationEngine {

    String getEngineName();

    void translate(
            String text,
            String sourceCode,
            String targetCode,
            boolean allowModelDownload,
            TranslationCallback callback
    );

    void release();
}
