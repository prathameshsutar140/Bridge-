package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.translator.TranslationError;
import com.example.bridge.translator.TranslationResult;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Unit tests for BRIDGE LanguageRegistry, capability metadata, Translation models,
 * Room entities, and database migration metadata.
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
    public void databaseMigrationOneToTwoTargetsCorrectVersions() {
        assertNotNull(BridgeDatabase.MIGRATION_1_2);
        assertEquals(1, BridgeDatabase.MIGRATION_1_2.startVersion);
        assertEquals(2, BridgeDatabase.MIGRATION_1_2.endVersion);
    }
}
