package com.example.bridge.translator;

/**
 * Typed translation error carrying both an error category and a user-friendly explanation.
 */
public class TranslationError {

    public enum Type {
        EMPTY_INPUT,
        INPUT_TOO_LONG,
        UNSUPPORTED_LANGUAGE_PAIR,
        MODEL_UNAVAILABLE,
        MODEL_DOWNLOAD_FAILED,
        NO_INTERNET,
        LANGUAGE_DETECTION_FAILED,
        TRANSLATION_FAILED
    }

    private final Type type;
    private final String message;

    public TranslationError(Type type, String message) {
        this.type = type;
        this.message = message;
    }

    public Type getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }
}
