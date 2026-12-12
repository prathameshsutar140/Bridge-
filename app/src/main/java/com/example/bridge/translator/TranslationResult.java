package com.example.bridge.translator;

/**
 * Immutable result returned by a TranslationEngine implementation.
 */
public class TranslationResult {

    private final String sourceText;
    private final String translatedText;
    private final String resolvedSourceCode;
    private final String targetCode;
    private final boolean autoDetected;
    private final String engineUsed;

    public TranslationResult(
            String sourceText,
            String translatedText,
            String resolvedSourceCode,
            String targetCode,
            boolean autoDetected,
            String engineUsed) {
        this.sourceText = sourceText;
        this.translatedText = translatedText;
        this.resolvedSourceCode = resolvedSourceCode;
        this.targetCode = targetCode;
        this.autoDetected = autoDetected;
        this.engineUsed = engineUsed;
    }

    public String getSourceText() {
        return sourceText;
    }

    public String getTranslatedText() {
        return translatedText;
    }

    public String getResolvedSourceCode() {
        return resolvedSourceCode;
    }

    public String getTargetCode() {
        return targetCode;
    }

    public boolean isAutoDetected() {
        return autoDetected;
    }

    public String getEngineUsed() {
        return engineUsed;
    }
}
