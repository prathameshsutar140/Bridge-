package com.example.bridge.data.local;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Room Entity storing an individual translated message inside a Live Conversation session.
 */
@Entity(
        tableName = "conversation_messages",
        foreignKeys = @ForeignKey(
                entity = ConversationEntity.class,
                parentColumns = "id",
                childColumns = "conversation_id",
                onDelete = ForeignKey.CASCADE
        ),
        indices = @Index(value = "conversation_id")
)
public class ConversationMessageEntity {

    public static final int SPEAKER_A = 1;
    public static final int SPEAKER_B = 2;

    @PrimaryKey(autoGenerate = true)
    private long id;

    @ColumnInfo(name = "conversation_id")
    private long conversationId;

    @ColumnInfo(name = "speaker_role")
    private int speakerRole;

    @NonNull
    @ColumnInfo(name = "source_language")
    private String sourceLanguage = "";

    @NonNull
    @ColumnInfo(name = "target_language")
    private String targetLanguage = "";

    @NonNull
    @ColumnInfo(name = "original_text")
    private String originalText = "";

    @NonNull
    @ColumnInfo(name = "translated_text")
    private String translatedText = "";

    @ColumnInfo(name = "engine_used")
    private String engineUsed;

    @ColumnInfo(name = "created_at")
    private long createdAt;

    public ConversationMessageEntity() {
    }

    @Ignore
    public ConversationMessageEntity(
            long conversationId,
            int speakerRole,
            @NonNull String sourceLanguage,
            @NonNull String targetLanguage,
            @NonNull String originalText,
            @NonNull String translatedText,
            String engineUsed,
            long createdAt) {
        this.conversationId = conversationId;
        this.speakerRole = speakerRole;
        this.sourceLanguage = sourceLanguage;
        this.targetLanguage = targetLanguage;
        this.originalText = originalText;
        this.translatedText = translatedText;
        this.engineUsed = engineUsed;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getConversationId() {
        return conversationId;
    }

    public void setConversationId(long conversationId) {
        this.conversationId = conversationId;
    }

    public int getSpeakerRole() {
        return speakerRole;
    }

    public void setSpeakerRole(int speakerRole) {
        this.speakerRole = speakerRole;
    }

    @NonNull
    public String getSourceLanguage() {
        return sourceLanguage;
    }

    public void setSourceLanguage(@NonNull String sourceLanguage) {
        this.sourceLanguage = sourceLanguage;
    }

    @NonNull
    public String getTargetLanguage() {
        return targetLanguage;
    }

    public void setTargetLanguage(@NonNull String targetLanguage) {
        this.targetLanguage = targetLanguage;
    }

    @NonNull
    public String getOriginalText() {
        return originalText;
    }

    public void setOriginalText(@NonNull String originalText) {
        this.originalText = originalText;
    }

    @NonNull
    public String getTranslatedText() {
        return translatedText;
    }

    public void setTranslatedText(@NonNull String translatedText) {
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

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
