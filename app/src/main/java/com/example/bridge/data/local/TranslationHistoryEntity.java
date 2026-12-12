package com.example.bridge.data.local;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Room Entity representing a saved translation record in SQLite.
 * Corresponds to the TranslationHistory schema specified for BRIDGE.
 */
@Entity(tableName = "translation_history")
public class TranslationHistoryEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    @ColumnInfo(name = "source_text")
    private String sourceText;

    @ColumnInfo(name = "translated_text")
    private String translatedText;

    @ColumnInfo(name = "source_language")
    private String sourceLanguage;

    @ColumnInfo(name = "target_language")
    private String targetLanguage;

    @ColumnInfo(name = "translation_engine")
    private String translationEngine;

    @ColumnInfo(name = "created_at")
    private long createdAt;

    @ColumnInfo(name = "is_favorite")
    private boolean isFavorite;

    public TranslationHistoryEntity() {
    }

    @Ignore
    public TranslationHistoryEntity(
            String sourceText,
            String translatedText,
            String sourceLanguage,
            String targetLanguage,
            String translationEngine,
            long createdAt,
            boolean isFavorite) {
        this.sourceText = sourceText;
        this.translatedText = translatedText;
        this.sourceLanguage = sourceLanguage;
        this.targetLanguage = targetLanguage;
        this.translationEngine = translationEngine;
        this.createdAt = createdAt;
        this.isFavorite = isFavorite;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getSourceText() {
        return sourceText;
    }

    public void setSourceText(String sourceText) {
        this.sourceText = sourceText;
    }

    public String getTranslatedText() {
        return translatedText;
    }

    public void setTranslatedText(String translatedText) {
        this.translatedText = translatedText;
    }

    public String getSourceLanguage() {
        return sourceLanguage;
    }

    public void setSourceLanguage(String sourceLanguage) {
        this.sourceLanguage = sourceLanguage;
    }

    public String getTargetLanguage() {
        return targetLanguage;
    }

    public void setTargetLanguage(String targetLanguage) {
        this.targetLanguage = targetLanguage;
    }

    public String getTranslationEngine() {
        return translationEngine;
    }

    public void setTranslationEngine(String translationEngine) {
        this.translationEngine = translationEngine;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isFavorite() {
        return isFavorite;
    }

    public void setFavorite(boolean favorite) {
        isFavorite = favorite;
    }
}
