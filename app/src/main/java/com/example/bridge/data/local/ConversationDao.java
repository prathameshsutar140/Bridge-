package com.example.bridge.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

/**
 * Room DAO for optional Live Conversation sessions and message turns.
 */
@Dao
public interface ConversationDao {

    @Insert
    long insertConversation(ConversationEntity conversation);

    @Query("UPDATE conversations SET updated_at = :updatedAt, title = :title WHERE id = :conversationId")
    void updateConversationHeader(long conversationId, String title, long updatedAt);

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    void deleteConversationById(long conversationId);

    @Query("DELETE FROM conversations")
    void deleteAllConversations();

    @Query("SELECT * FROM conversations ORDER BY updated_at DESC")
    LiveData<List<ConversationEntity>> getAllConversations();

    @Insert
    long insertMessage(ConversationMessageEntity message);

    @Query("UPDATE conversation_messages SET original_text = :originalText, translated_text = :translatedText, engine_used = :engineUsed WHERE id = :messageId")
    void updateMessageTexts(long messageId, String originalText, String translatedText, String engineUsed);

    @Query("SELECT * FROM conversation_messages WHERE conversation_id = :conversationId ORDER BY created_at ASC, id ASC")
    List<ConversationMessageEntity> getMessagesForConversationSync(long conversationId);

    @Query("DELETE FROM conversation_messages WHERE conversation_id = :conversationId")
    void deleteMessagesForConversation(long conversationId);

    @Query("SELECT * FROM conversations ORDER BY updated_at DESC")
    List<ConversationEntity> getAllConversationsSync();

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    ConversationEntity getConversationByIdSync(long conversationId);

    @Query("SELECT * FROM conversations WHERE created_at = :createdAt AND speaker_a_lang = :speakerALang AND speaker_b_lang = :speakerBLang LIMIT 1")
    ConversationEntity findMatchingConversationSync(long createdAt, String speakerALang, String speakerBLang);

    @Query("SELECT * FROM conversation_messages WHERE conversation_id = :conversationId AND created_at = :createdAt AND speaker_role = :speakerRole AND original_text = :originalText LIMIT 1")
    ConversationMessageEntity findMatchingMessageSync(long conversationId, long createdAt, int speakerRole, String originalText);
}
