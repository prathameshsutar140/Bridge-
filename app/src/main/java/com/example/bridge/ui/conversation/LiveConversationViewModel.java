package com.example.bridge.ui.conversation;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.data.local.ConversationEntity;
import com.example.bridge.data.local.ConversationMessageEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.data.repository.ConversationRepository;
import com.example.bridge.translator.MlKitTranslationEngine;
import com.example.bridge.translator.TranslationCallback;
import com.example.bridge.translator.TranslationEngine;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ViewModel for Live Conversation managing two concrete speaker languages,
 * ephemeral or optional Room-persisted conversation turns, and manual text correction.
 */
public class LiveConversationViewModel extends AndroidViewModel {

    public interface TurnTranslationListener {
        void onTurnTranslated(ConversationUiMessage message);
    }

    private final TranslationEngine translationEngine;
    private final ConversationRepository conversationRepository;
    private final BridgePreferences preferences;
    private final AtomicLong localIdGenerator = new AtomicLong(1L);

    private final MutableLiveData<String> speakerALang = new MutableLiveData<>();
    private final MutableLiveData<String> speakerBLang = new MutableLiveData<>();
    private final MutableLiveData<List<ConversationUiMessage>> messages =
            new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> saveHistoryEnabled = new MutableLiveData<>();
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    private long activeSessionId = -1L;

    public LiveConversationViewModel(@NonNull Application application) {
        super(application);
        this.translationEngine = new MlKitTranslationEngine(application);
        this.conversationRepository = new ConversationRepository(application);
        this.preferences = new BridgePreferences(application);

        String prefSource = preferences.getSourceLanguageCode();
        if (LanguageRegistry.AUTO_CODE.equals(prefSource)) {
            prefSource = LanguageRegistry.DEFAULT_SOURCE_CODE;
        }
        String prefTarget = preferences.getTargetLanguageCode();
        if (prefTarget.equals(prefSource)) {
            prefTarget = "en".equals(prefSource) ? "hi" : "en";
        }

        speakerALang.setValue(prefSource);
        speakerBLang.setValue(prefTarget);
        saveHistoryEnabled.setValue(preferences.isSaveConversationHistory());
    }

    public LiveData<String> getSpeakerALang() {
        return speakerALang;
    }

    public LiveData<String> getSpeakerBLang() {
        return speakerBLang;
    }

    public LiveData<List<ConversationUiMessage>> getMessages() {
        return messages;
    }

    public LiveData<Boolean> getSaveHistoryEnabled() {
        return saveHistoryEnabled;
    }

    public LiveData<String> getStatusMessage() {
        return statusMessage;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<List<ConversationEntity>> getSavedConversations() {
        return conversationRepository.getAllConversations();
    }

    public String getSpeakerACode() {
        String val = speakerALang.getValue();
        return val != null ? val : LanguageRegistry.DEFAULT_SOURCE_CODE;
    }

    public String getSpeakerBCode() {
        String val = speakerBLang.getValue();
        return val != null ? val : LanguageRegistry.DEFAULT_TARGET_CODE;
    }

    public void setSpeakerALang(String code) {
        if (code != null && !LanguageRegistry.AUTO_CODE.equals(code)) {
            speakerALang.setValue(code);
        }
    }

    public void setSpeakerBLang(String code) {
        if (code != null && !LanguageRegistry.AUTO_CODE.equals(code)) {
            speakerBLang.setValue(code);
        }
    }

    public void swapSpeakerLanguages() {
        String a = getSpeakerACode();
        String b = getSpeakerBCode();
        speakerALang.setValue(b);
        speakerBLang.setValue(a);
    }

    public void setSaveHistoryEnabled(boolean enabled) {
        preferences.setSaveConversationHistory(enabled);
        saveHistoryEnabled.setValue(enabled);
    }

    public void submitSpeakerUtterance(
            int speakerRole,
            String spokenText,
            TurnTranslationListener turnListener) {
        String trimmed = spokenText != null ? spokenText.trim() : "";
        if (trimmed.isEmpty()) {
            errorMessage.setValue("Speak or enter a message first.");
            return;
        }

        String srcCode = speakerRole == ConversationMessageEntity.SPEAKER_A
                ? getSpeakerACode()
                : getSpeakerBCode();
        String tgtCode = speakerRole == ConversationMessageEntity.SPEAKER_A
                ? getSpeakerBCode()
                : getSpeakerACode();

        errorMessage.setValue(null);
        translationEngine.translate(trimmed, srcCode, tgtCode, true, new TranslationCallback() {
            @Override
            public void onStatusUpdate(String msg) {
                statusMessage.postValue(msg);
            }

            @Override
            public void onSuccess(TranslationResult result) {
                long now = System.currentTimeMillis();
                ConversationUiMessage uiMessage = new ConversationUiMessage(
                        localIdGenerator.getAndIncrement(),
                        -1L,
                        speakerRole,
                        result.getResolvedSourceCode(),
                        result.getTargetCode(),
                        result.getSourceText(),
                        result.getTranslatedText(),
                        result.getEngineUsed(),
                        now
                );

                List<ConversationUiMessage> updated = currentListCopy();
                updated.add(uiMessage);
                messages.postValue(updated);
                statusMessage.postValue(null);

                if (preferences.isSaveConversationHistory()) {
                    persistMessage(uiMessage);
                }

                if (turnListener != null) {
                    turnListener.onTurnTranslated(uiMessage);
                }
            }

            @Override
            public void onError(TranslationError error) {
                statusMessage.postValue(null);
                errorMessage.postValue(error.getMessage());
            }
        });
    }

    public void editAndRetranslateMessage(ConversationUiMessage target, String correctedOriginalText) {
        String trimmed = correctedOriginalText != null ? correctedOriginalText.trim() : "";
        if (target == null || trimmed.isEmpty()) {
            return;
        }
        errorMessage.setValue(null);
        translationEngine.translate(
                trimmed,
                target.getSourceLanguage(),
                target.getTargetLanguage(),
                true,
                new TranslationCallback() {
                    @Override
                    public void onStatusUpdate(String msg) {
                        statusMessage.postValue(msg);
                    }

                    @Override
                    public void onSuccess(TranslationResult result) {
                        List<ConversationUiMessage> updated = new ArrayList<>();
                        for (ConversationUiMessage item : currentListCopy()) {
                            if (item.getLocalId() == target.getLocalId()) {
                                item.setOriginalText(trimmed);
                                item.setTranslatedText(result.getTranslatedText());
                                item.setEngineUsed(result.getEngineUsed());
                            }
                            updated.add(item);
                        }
                        messages.postValue(updated);
                        statusMessage.postValue(null);

                        if (target.getDbMessageId() > 0) {
                            conversationRepository.updateMessageTexts(
                                    target.getDbMessageId(),
                                    trimmed,
                                    result.getTranslatedText(),
                                    result.getEngineUsed()
                            );
                        }
                    }

                    @Override
                    public void onError(TranslationError error) {
                        statusMessage.postValue(null);
                        errorMessage.postValue(error.getMessage());
                    }
                }
        );
    }

    private void persistMessage(ConversationUiMessage uiMessage) {
        String title = buildSessionTitle(uiMessage.getOriginalText());
        if (activeSessionId <= 0) {
            conversationRepository.createConversation(
                    getSpeakerACode(),
                    getSpeakerBCode(),
                    title,
                    conversationId -> {
                        activeSessionId = conversationId;
                        saveTurnToExistingSession(conversationId, uiMessage, title);
                    }
            );
        } else {
            saveTurnToExistingSession(activeSessionId, uiMessage, title);
        }
    }

    private void saveTurnToExistingSession(
            long sessionId,
            ConversationUiMessage uiMessage,
            String title) {
        conversationRepository.addMessage(
                sessionId,
                uiMessage.getSpeakerRole(),
                uiMessage.getSourceLanguage(),
                uiMessage.getTargetLanguage(),
                uiMessage.getOriginalText(),
                uiMessage.getTranslatedText(),
                uiMessage.getEngineUsed(),
                title,
                uiMessage::setDbMessageId
        );
    }

    private String buildSessionTitle(String firstText) {
        LanguageItem a = LanguageRegistry.getByCode(getSpeakerACode());
        LanguageItem b = LanguageRegistry.getByCode(getSpeakerBCode());
        String snippet = firstText.length() > 36 ? firstText.substring(0, 36) + "…" : firstText;
        return a.getEnglishName() + " ↔ " + b.getEnglishName() + ": " + snippet;
    }

    public void loadSavedConversation(ConversationEntity session) {
        if (session == null) {
            return;
        }
        activeSessionId = session.getId();
        speakerALang.setValue(session.getSpeakerALang());
        speakerBLang.setValue(session.getSpeakerBLang());

        conversationRepository.loadMessages(session.getId(), dbMessages -> {
            List<ConversationUiMessage> loaded = new ArrayList<>();
            if (dbMessages != null) {
                for (ConversationMessageEntity entity : dbMessages) {
                    loaded.add(new ConversationUiMessage(
                            localIdGenerator.getAndIncrement(),
                            entity.getId(),
                            entity.getSpeakerRole(),
                            entity.getSourceLanguage(),
                            entity.getTargetLanguage(),
                            entity.getOriginalText(),
                            entity.getTranslatedText(),
                            entity.getEngineUsed(),
                            entity.getCreatedAt()
                    ));
                }
            }
            messages.setValue(loaded);
        });
    }

    public void deleteSavedConversation(long conversationId) {
        conversationRepository.deleteConversation(conversationId);
        if (activeSessionId == conversationId) {
            clearCurrentConversation();
        }
    }

    public void clearCurrentConversation() {
        activeSessionId = -1L;
        messages.setValue(new ArrayList<>());
        errorMessage.setValue(null);
        statusMessage.setValue(null);
    }

    private List<ConversationUiMessage> currentListCopy() {
        List<ConversationUiMessage> current = messages.getValue();
        return current != null ? new ArrayList<>(current) : new ArrayList<>();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        translationEngine.release();
    }
}
