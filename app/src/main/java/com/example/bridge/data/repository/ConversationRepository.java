package com.example.bridge.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.ConversationDao;
import com.example.bridge.data.local.ConversationEntity;
import com.example.bridge.data.local.ConversationMessageEntity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Repository for optional text-only Live Conversation sessions stored in Room.
 */
public class ConversationRepository {

    public interface SessionCreatedCallback {
        void onCreated(long conversationId);
    }

    public interface MessageSavedCallback {
        void onSaved(long messageId);
    }

    public interface MessagesLoadedCallback {
        void onLoaded(List<ConversationMessageEntity> messages);
    }

    private final ConversationDao dao;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    public ConversationRepository(Context context) {
        this.dao = BridgeDatabase.getInstance(context).conversationDao();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public LiveData<List<ConversationEntity>> getAllConversations() {
        return dao.getAllConversations();
    }

    public void createConversation(
            String speakerALang,
            String speakerBLang,
            String title,
            SessionCreatedCallback callback) {
        long now = System.currentTimeMillis();
        executorService.execute(() -> {
            long id = dao.insertConversation(
                    new ConversationEntity(speakerALang, speakerBLang, title, now, now));
            if (callback != null) {
                mainHandler.post(() -> callback.onCreated(id));
            }
        });
    }

    public void addMessage(
            long conversationId,
            int speakerRole,
            String sourceLanguage,
            String targetLanguage,
            String originalText,
            String translatedText,
            String engineUsed,
            String sessionTitle,
            MessageSavedCallback callback) {
        long now = System.currentTimeMillis();
        executorService.execute(() -> {
            long messageId = dao.insertMessage(new ConversationMessageEntity(
                    conversationId,
                    speakerRole,
                    sourceLanguage,
                    targetLanguage,
                    originalText,
                    translatedText,
                    engineUsed,
                    now
            ));
            dao.updateConversationHeader(conversationId, sessionTitle, now);
            if (callback != null) {
                mainHandler.post(() -> callback.onSaved(messageId));
            }
        });
    }

    public void updateMessageTexts(
            long messageId,
            String originalText,
            String translatedText,
            String engineUsed) {
        executorService.execute(() ->
                dao.updateMessageTexts(messageId, originalText, translatedText, engineUsed));
    }

    public void loadMessages(long conversationId, MessagesLoadedCallback callback) {
        executorService.execute(() -> {
            List<ConversationMessageEntity> messages =
                    dao.getMessagesForConversationSync(conversationId);
            if (callback != null) {
                mainHandler.post(() -> callback.onLoaded(messages));
            }
        });
    }

    public void deleteConversation(long conversationId) {
        executorService.execute(() -> dao.deleteConversationById(conversationId));
    }

    public void clearAllConversations() {
        executorService.execute(dao::deleteAllConversations);
    }
}
