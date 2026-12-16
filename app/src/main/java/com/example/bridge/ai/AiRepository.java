package com.example.bridge.ai;

/**
 * Single repository boundary for all BRIDGE generative AI assistance features.
 * Allows swapping between Firebase AI Logic and sample preview implementations cleanly.
 */
public interface AiRepository {

    void analyzeTranslation(
            String sourceText,
            String translatedText,
            String sourceLanguageCode,
            String targetLanguageCode,
            AiAssistCallback callback);

    void suggestConversationReplies(
            String latestMessageText,
            String speakerALangCode,
            String speakerBLangCode,
            AiAssistCallback callback);
}
