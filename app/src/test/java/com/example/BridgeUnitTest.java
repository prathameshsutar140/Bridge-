package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.speech.SpeechRecognizer;

import com.example.bridge.ai.AiAssistResult;
import com.example.bridge.ai.FirebaseAiRepository;
import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.ConversationEntity;
import com.example.bridge.data.local.ConversationMessageEntity;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.ocr.ImageQualityAnalyzer;
import com.example.bridge.ocr.OcrScriptMapper;
import com.example.bridge.speech.SpeechLocaleMapper;
import com.example.bridge.speech.SpeechRecognitionHelper;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;
import com.example.bridge.cloud.CloudSyncRepository;
import com.example.bridge.cloud.FirestoreErrorHandler;
import com.example.bridge.cloud.model.CloudConversationMessage;
import com.example.bridge.cloud.model.CloudConversationSession;
import com.example.bridge.cloud.model.CloudTranslationRecord;
import com.example.bridge.cloud.model.UserSyncProfile;
import com.google.firebase.ai.type.QuotaExceededException;
import com.google.firebase.ai.type.ServerException;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Unit tests for BRIDGE LanguageRegistry, capability metadata, Translation models,
 * Room entities, database migration metadata, AI Logic helpers, and Cloud Sync models.
 */
public class BridgeUnitTest {

    @Test
    public void registryContainsAllTwentyRequiredLanguages() {
        List<LanguageItem> languages = LanguageRegistry.getAllSupportedLanguages(false);
        assertEquals(20, languages.size());
        assertEquals(20, LanguageRegistry.getSupportedCount());

        List<String> expectedCodes = Arrays.asList(
                "en", "hi", "mr", "gu", "bn", "ta", "te", "kn", "ml", "pa",
                "ur", "es", "fr", "de", "ar", "pt", "ja", "ko", "zh", "id"
        );
        for (String code : expectedCodes) {
            LanguageItem item = LanguageRegistry.getByCode(code);
            assertNotNull(item);
            assertEquals(code, item.getCode());
        }
    }

    @Test
    public void registryIncludesAutoDetectOnlyWhenRequested() {
        List<LanguageItem> withoutAuto = LanguageRegistry.getAllSupportedLanguages(false);
        assertEquals(20, withoutAuto.size());
        assertFalse(withoutAuto.get(0).isAutoDetect());

        List<LanguageItem> withAuto = LanguageRegistry.getAllSupportedLanguages(true);
        assertEquals(21, withAuto.size());
        assertTrue(withAuto.get(0).isAutoDetect());
        assertEquals("auto", withAuto.get(0).getCode());
    }

    @Test
    public void searchMatchesEnglishNativeAndIsoCodes() {
        List<LanguageItem> hindiByNative = LanguageRegistry.search("हिन्दी", false);
        assertEquals(1, hindiByNative.size());
        assertEquals("hi", hindiByNative.get(0).getCode());

        List<LanguageItem> marathiByEnglish = LanguageRegistry.search("marathi", false);
        assertEquals(1, marathiByEnglish.size());
        assertEquals("मराठी", marathiByEnglish.get(0).getNativeName());

        List<LanguageItem> japaneseByCode = LanguageRegistry.search("ja", false);
        assertFalse(japaneseByCode.isEmpty());
        assertEquals("Japanese", japaneseByCode.get(0).getEnglishName());
    }

    @Test
    public void capabilityFlagsDoNotAssumeUniformSupport() {
        LanguageItem punjabi = LanguageRegistry.getByCode("pa");
        assertTrue(punjabi.isSupportsSpeechRecognition());
        assertFalse(punjabi.isSupportsTts());
        assertFalse(punjabi.isSupportsOnDeviceOcr());

        LanguageItem english = LanguageRegistry.getByCode("en");
        assertTrue(english.isSupportsSpeechRecognition());
        assertTrue(english.isSupportsTts());
        assertTrue(english.isSupportsOnDeviceOcr());
        assertEquals(LanguageItem.ModelStatus.DOWNLOADED, english.getModelStatus());
    }

    @Test
    public void unknownCodeFallsBackSafelyToDefaultSource() {
        LanguageItem fallback = LanguageRegistry.getByCode("unknown_xyz");
        assertNotNull(fallback);
        assertEquals(LanguageRegistry.DEFAULT_SOURCE_CODE, fallback.getCode());
    }

    @Test
    public void translationResultAndErrorCarryExpectedMetadata() {
        TranslationResult result = new TranslationResult(
                "Hello", "नमस्ते", "en", "hi", true, "ML Kit On-Device (Offline)");
        assertEquals("Hello", result.getSourceText());
        assertEquals("नमस्ते", result.getTranslatedText());
        assertEquals("en", result.getResolvedSourceCode());
        assertEquals("hi", result.getTargetCode());
        assertTrue(result.isAutoDetected());
        assertEquals("ML Kit On-Device (Offline)", result.getEngineUsed());

        TranslationError error = new TranslationError(
                TranslationError.Type.NO_INTERNET, "No internet connection.");
        assertEquals(TranslationError.Type.NO_INTERNET, error.getType());
        assertEquals("No internet connection.", error.getMessage());
    }

    @Test
    public void translationHistoryEntityStoresFieldsAndFavoriteState() {
        long now = 1700000000000L;
        TranslationHistoryEntity entity = new TranslationHistoryEntity(
                "Good morning", "सुप्रभात", "en", "hi", "ML Kit On-Device", now, false);
        entity.setId(42L);
        assertEquals(42L, entity.getId());
        assertFalse(entity.isFavorite());

        entity.setFavorite(true);
        assertTrue(entity.isFavorite());
        assertEquals("सुप्रभात", entity.getTranslatedText());
        assertEquals(now, entity.getCreatedAt());
    }

    @Test
    public void languagePackEntityTracksDownloadStateTransitions() {
        long timestamp = 1700000005000L;
        LanguagePackEntity pack = new LanguagePackEntity(
                "hi", "Hindi", LanguagePackEntity.STATUS_NOT_DOWNLOADED, timestamp);

        assertEquals("hi", pack.getLanguageCode());
        assertEquals("Hindi", pack.getLanguageName());
        assertEquals(timestamp, pack.getLastUpdated());
        assertFalse(pack.isDownloaded());

        pack.setDownloadStatus(LanguagePackEntity.STATUS_DOWNLOADING);
        assertFalse(pack.isDownloaded());

        pack.setDownloadStatus(LanguagePackEntity.STATUS_FAILED);
        assertFalse(pack.isDownloaded());

        pack.setDownloadStatus(LanguagePackEntity.STATUS_DOWNLOADED);
        assertTrue(pack.isDownloaded());
    }

    @Test
    public void databaseMigrationsTargetExpectedVersions() {
        assertNotNull(BridgeDatabase.MIGRATION_1_2);
        assertEquals(1, BridgeDatabase.MIGRATION_1_2.startVersion);
        assertEquals(2, BridgeDatabase.MIGRATION_1_2.endVersion);

        assertNotNull(BridgeDatabase.MIGRATION_2_3);
        assertEquals(2, BridgeDatabase.MIGRATION_2_3.startVersion);
        assertEquals(3, BridgeDatabase.MIGRATION_2_3.endVersion);
    }

    @Test
    public void speechLocaleMapperMapsLanguagesAndRespectsCapabilities() {
        assertEquals("en-US", SpeechLocaleMapper.toSpeechLocaleTag("en"));
        assertEquals("hi-IN", SpeechLocaleMapper.toSpeechLocaleTag("hi"));
        assertEquals("ja-JP", SpeechLocaleMapper.toSpeechLocaleTag("ja"));
        assertEquals(null, SpeechLocaleMapper.toSpeechLocaleTag(LanguageRegistry.AUTO_CODE));

        assertFalse(SpeechLocaleMapper.isSpeechSupported(LanguageRegistry.AUTO_CODE));
        assertTrue(SpeechLocaleMapper.isSpeechSupported("pa"));
        assertFalse(SpeechLocaleMapper.isTtsSupported("pa"));
        assertTrue(SpeechLocaleMapper.isTtsSupported("en"));
    }

    @Test
    public void speechErrorMapperProducesReadableMessages() {
        String noMatch = SpeechRecognitionHelper.mapErrorCode(SpeechRecognizer.ERROR_NO_MATCH);
        assertNotNull(noMatch);
        assertTrue(noMatch.contains("Retry"));

        String perm = SpeechRecognitionHelper.mapErrorCode(
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
        assertNotNull(perm);
        assertTrue(perm.toLowerCase().contains("permission"));
    }

    @Test
    public void conversationEntitiesStoreSpeakerRolesAndTranscripts() {
        long now = 1700000010000L;
        ConversationEntity session = new ConversationEntity(
                "en", "hi", "English ↔ Hindi: Hello", now, now);
        session.setId(7L);
        assertEquals(7L, session.getId());
        assertEquals("en", session.getSpeakerALang());
        assertEquals("hi", session.getSpeakerBLang());

        ConversationMessageEntity msg = new ConversationMessageEntity(
                7L,
                ConversationMessageEntity.SPEAKER_B,
                "hi",
                "en",
                "नमस्ते",
                "Hello",
                "ML Kit On-Device",
                now
        );
        assertEquals(ConversationMessageEntity.SPEAKER_B, msg.getSpeakerRole());
        assertEquals("नमस्ते", msg.getOriginalText());
        assertEquals("Hello", msg.getTranslatedText());
    }

    @Test
    public void ocrScriptMapperRoutesSupportedAndFallbackScripts() {
        assertEquals(OcrScriptMapper.OcrScript.LATIN, OcrScriptMapper.resolveScript("en"));
        assertEquals(OcrScriptMapper.OcrScript.DEVANAGARI, OcrScriptMapper.resolveScript("hi"));
        assertEquals(OcrScriptMapper.OcrScript.DEVANAGARI, OcrScriptMapper.resolveScript("mr"));
        assertEquals(OcrScriptMapper.OcrScript.CHINESE, OcrScriptMapper.resolveScript("zh"));
        assertEquals(OcrScriptMapper.OcrScript.JAPANESE, OcrScriptMapper.resolveScript("ja"));
        assertEquals(OcrScriptMapper.OcrScript.KOREAN, OcrScriptMapper.resolveScript("ko"));
        assertEquals(
                OcrScriptMapper.OcrScript.UNSUPPORTED_ON_DEVICE,
                OcrScriptMapper.resolveScript("ta"));

        assertTrue(OcrScriptMapper.isScriptSupportedOnDevice("hi"));
        assertFalse(OcrScriptMapper.isScriptSupportedOnDevice("ar"));
    }

    @Test
    public void imageQualityAnalyzerFlagsDarkBlurryAndLowResImages() {
        ImageQualityAnalyzer.QualityReport good =
                ImageQualityAnalyzer.evaluateMetrics(1080, 1920, 130.0, 24.0);
        assertFalse(good.isPoorQuality());

        ImageQualityAnalyzer.QualityReport lowRes =
                ImageQualityAnalyzer.evaluateMetrics(200, 150, 128.0, 22.0);
        assertTrue(lowRes.isPoorQuality());
        assertTrue(lowRes.getWarningMessage().contains("resolution"));

        ImageQualityAnalyzer.QualityReport tooDark =
                ImageQualityAnalyzer.evaluateMetrics(1080, 1920, 25.0, 20.0);
        assertTrue(tooDark.isPoorQuality());
        assertTrue(tooDark.getWarningMessage().contains("dark"));

        ImageQualityAnalyzer.QualityReport blurry =
                ImageQualityAnalyzer.evaluateMetrics(1080, 1920, 120.0, 5.0);
        assertTrue(blurry.isPoorQuality());
        assertTrue(blurry.getWarningMessage().contains("blurry"));
    }

    @Test
    public void firebaseAiBuildsGroundedPromptsAndLiveResultModel() {
        String translationPrompt = FirebaseAiRepository.buildTranslationPrompt(
                "Break a leg", "शुभकामनाएं", "English", "Hindi");
        assertTrue(translationPrompt.contains("English"));
        assertTrue(translationPrompt.contains("Hindi"));
        assertTrue(translationPrompt.contains("Break a leg"));
        assertTrue(translationPrompt.contains("शुभकामनाएं"));

        String convPrompt = FirebaseAiRepository.buildConversationPrompt(
                "Where is the station?", "English", "Japanese");
        assertTrue(convPrompt.contains("Speaker A (English)"));
        assertTrue(convPrompt.contains("Speaker B (Japanese)"));
        assertTrue(convPrompt.contains("Where is the station?"));

        AiAssistResult liveResult = new AiAssistResult(
                false,
                "Good luck today!",
                "Wishing you great success.",
                "You've got this!",
                "Theater idiom meaning good luck.",
                "Use polite tone with elders.",
                Arrays.asList("Thank you!", "See you soon.")
        );
        assertFalse(liveResult.isSamplePreview());
        assertEquals(2, liveResult.getConversationSuggestions().size());
    }

    @Test
    public void firebaseAiFailoverDistinguishesTransientFromAuthErrors() {
        assertTrue(FirebaseAiRepository.isTransientError(new TimeoutException("Timed out")));
        assertTrue(FirebaseAiRepository.isTransientError(
                new QuotaExceededException("429 quota exceeded", null)));
        assertTrue(FirebaseAiRepository.isTransientError(
                new ServerException("503 Service unavailable", null)));

        assertFalse(FirebaseAiRepository.isTransientError(
                new ServerException("403 App Check token rejected", null)));
        assertFalse(FirebaseAiRepository.isTransientError(
                new ServerException("400 Invalid thinking level", null)));
    }

    @Test
    public void cloudDocIdsAreDeterministicAndRulesCompliant() {
        long now = 1700000020000L;
        TranslationHistoryEntity tr = new TranslationHistoryEntity(
                "Hello world", "Hola mundo", "en", "es", "ML Kit On-Device", now, true);
        String id1 = CloudSyncRepository.buildTranslationDocId(tr);
        String id2 = CloudSyncRepository.buildTranslationDocId(tr);
        assertNotNull(id1);
        assertEquals(id1, id2);
        assertTrue(id1.matches("^tr_[a-zA-Z0-9_\\-]+$"));

        ConversationEntity conv = new ConversationEntity("en", "hi", "Chat", now, now);
        String convId = CloudSyncRepository.buildConversationDocId(conv);
        assertNotNull(convId);
        assertTrue(convId.matches("^conv_[a-zA-Z0-9_\\-]+$"));

        ConversationMessageEntity msg = new ConversationMessageEntity(
                1L, 1, "en", "hi", "Hello", "नमस्ते", "Offline ML Kit", now);
        String msgId = CloudSyncRepository.buildMessageDocId(msg);
        assertNotNull(msgId);
        assertTrue(msgId.matches("^msg_[a-zA-Z0-9_\\-]+$"));
    }

    @Test
    public void cloudPojoDefaultsAndFriendlyErrorsAreSafe() {
        UserSyncProfile profile = new UserSyncProfile();
        assertEquals("", profile.getUserId());
        assertTrue(profile.isAutoSyncEnabled());

        CloudTranslationRecord rec = new CloudTranslationRecord();
        assertFalse(rec.isFavorite());

        CloudConversationSession session = new CloudConversationSession();
        assertEquals(0, session.getMessageCount());

        CloudConversationMessage msg = new CloudConversationMessage();
        assertEquals(1, msg.getSpeakerRole());

        String nullMsg = FirestoreErrorHandler.toFriendlyMessage(null);
        assertTrue(nullMsg.toLowerCase().contains("local data remains safe"));

        String quotaMsg = FirestoreErrorHandler.toFriendlyMessage(
                new IllegalStateException("Quota exceeded for free tier"));
        assertTrue(quotaMsg.toLowerCase().contains("quota"));

        String blankMsg = FirestoreErrorHandler.toFriendlyMessage(
                new IllegalStateException("   "));
        assertTrue(blankMsg.toLowerCase().contains("local data remains safe"));
    }
}
