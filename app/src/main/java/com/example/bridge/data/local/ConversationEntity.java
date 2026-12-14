package com.example.bridge.data.local;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Optional Room Entity storing a text-only Live Conversation session header.
 * Audio recordings are never stored.
 */
@Entity(tableName = "conversations")
public class ConversationEntity {

    @PrimaryKey(autoGenerate = true)
    private long id;

    @NonNull
    @ColumnInfo(name = "speaker_a_lang")
    private String speakerALang = "en";

    @NonNull
    @ColumnInfo(name = "speaker_b_lang")
    private String speakerBLang = "hi";

    @ColumnInfo(name = "title")
    private String title;

    @ColumnInfo(name = "created_at")
    private long createdAt;

    @ColumnInfo(name = "updated_at")
    private long updatedAt;

    public ConversationEntity() {
    }

    @Ignore
    public ConversationEntity(
            @NonNull String speakerALang,
            @NonNull String speakerBLang,
            String title,
            long createdAt,
            long updatedAt) {
        this.speakerALang = speakerALang;
        this.speakerBLang = speakerBLang;
        this.title = title;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    @NonNull
    public String getSpeakerALang() {
        return speakerALang;
    }

    public void setSpeakerALang(@NonNull String speakerALang) {
        this.speakerALang = speakerALang;
    }

    @NonNull
    public String getSpeakerBLang() {
        return speakerBLang;
    }

    public void setSpeakerBLang(@NonNull String speakerBLang) {
        this.speakerBLang = speakerBLang;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
