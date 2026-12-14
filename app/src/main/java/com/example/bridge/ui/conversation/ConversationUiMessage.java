package com.example.bridge.ui.conversation;

/**
 * UI model for a single turn in a Live Conversation session.
 */
public class ConversationUiMessage {

    private final long localId;
    private long dbMessageId;
    private final int speakerRole;
    private final String sourceLanguage;
    private final String targetLanguage;
    private String originalText;
    private String translatedText;
    private String engineUsed;
    private final long createdAt;

    public ConversationUiMessage(
            long localId,
            long dbMessageId,
            int speakerRole,
            String sourceLanguage,
            String targetLanguage,
            String originalText,
            String translatedText,
            String engineUsed,
            long createdAt) {
        this.localId = localId;
        this.dbMessageId = dbMessageId;
        this.speakerRole = speakerRole;
        this.sourceLanguage = sourceLanguage;
        this.targetLanguage = targetLanguage;
        this.originalText = originalText;
        this.translatedText = translatedText;
        this.engineUsed = engineUsed;
        this.createdAt = createdAt;
    }

    public long getLocalId() {
        return localId;
    }

    public long getDbMessageId() {
        return dbMessageId;
    }

    public void setDbMessageId(long dbMessageId) {
        this.dbMessageId = dbMessageId;
    }

    public int getSpeakerRole() {
        return speakerRole;
    }

    public String getSourceLanguage() {
        return sourceLanguage;
    }

    public String getTargetLanguage() {
        return targetLanguage;
    }

    public String getOriginalText() {
        return originalText;
    }

    public void setOriginalText(String originalText) {
        this.originalText = originalText;
    }

    public String getTranslatedText() {
        return translatedText;
    }

    public void setTranslatedText(String translatedText) {
        this.translatedText = translatedText;
    }

    public String getEngineUsed() {
        return engineUsed;
    }

    public void setEngineUsed(String engineUsed) {
        this.engineUsed = engineUsed;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
