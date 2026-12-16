package com.example.bridge.cloud.model;

import androidx.annotation.Keep;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Firestore POJO for /users/{userId}/conversations/{conversationId}.
 */
@Keep
@IgnoreExtraProperties
public class CloudConversationSession {

    @DocumentId
    private String id = "";
    private String userId = "";
    private String speakerALang = "en";
    private String speakerBLang = "hi";
    private String title = "";
    private long clientCreatedAt = 0L;
    private long clientUpdatedAt = 0L;
    private int messageCount = 0;
    @ServerTimestamp
    private Timestamp createdAt;
    @ServerTimestamp
    private Timestamp updatedAt;

    public CloudConversationSession() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getSpeakerALang() {
        return speakerALang;
    }

    public void setSpeakerALang(String speakerALang) {
        this.speakerALang = speakerALang;
    }

    public String getSpeakerBLang() {
        return speakerBLang;
    }

    public void setSpeakerBLang(String speakerBLang) {
        this.speakerBLang = speakerBLang;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public long getClientCreatedAt() {
        return clientCreatedAt;
    }

    public void setClientCreatedAt(long clientCreatedAt) {
        this.clientCreatedAt = clientCreatedAt;
    }

    public long getClientUpdatedAt() {
        return clientUpdatedAt;
    }

    public void setClientUpdatedAt(long clientUpdatedAt) {
        this.clientUpdatedAt = clientUpdatedAt;
    }

    public int getMessageCount() {
        return messageCount;
    }

    public void setMessageCount(int messageCount) {
        this.messageCount = messageCount;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }
}
