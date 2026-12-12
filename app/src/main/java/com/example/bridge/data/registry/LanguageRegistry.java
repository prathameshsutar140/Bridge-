package com.example.bridge.data.registry;

import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.model.LanguageItem.ModelStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Centralized registry of BRIDGE's 20 foundational languages plus Auto-Detect.
 *
 * <p>New languages can be added here without changing any UI or translation architecture.
 * Capability flags ensure we never falsely assume every language supports Speech, TTS, and
 * on-device ML Kit OCR equally.
 */
public final class LanguageRegistry {

    public static final String AUTO_CODE = "auto";
    public static final String DEFAULT_SOURCE_CODE = "en";
    public static final String DEFAULT_TARGET_CODE = "hi";

    private static final LanguageItem AUTO_LANGUAGE = new LanguageItem(
            AUTO_CODE,
            "Auto-Detect",
            "Automatic identification",
            false,
            false,
            true,
            ModelStatus.AUTO_DETECT
    );

    private static final Map<String, LanguageItem> REGISTRY = new LinkedHashMap<>();
    private static final List<LanguageItem> SUPPORTED_LANGUAGES;

    static {
        // 1 - 11: English & Indian / South Asian languages
        register("en", "English", "English", true, true, true);
        register("hi", "Hindi", "हिन्दी", true, true, true);
        register("mr", "Marathi", "मराठी", true, true, true);
        register("gu", "Gujarati", "ગુજરાતી", true, true, false);
        register("bn", "Bengali", "বাংলা", true, true, false);
        register("ta", "Tamil", "தமிழ்", true, true, false);
        register("te", "Telugu", "తెలుగు", true, true, false);
        register("kn", "Kannada", "ಕನ್ನಡ", true, true, false);
        register("ml", "Malayalam", "മലയാളം", true, true, false);
        register("pa", "Punjabi", "ਪੰਜਾਬੀ", true, false, false);
        register("ur", "Urdu", "اردو", true, true, false);

        // 12 - 20: Global languages
        register("es", "Spanish", "Español", true, true, true);
        register("fr", "French", "Français", true, true, true);
        register("de", "German", "Deutsch", true, true, true);
        register("ar", "Arabic", "العربية", true, true, false);
        register("pt", "Portuguese", "Português", true, true, true);
        register("ja", "Japanese", "日本語", true, true, true);
        register("ko", "Korean", "한국어", true, true, true);
        register("zh", "Chinese", "中文", true, true, true);
        register("id", "Indonesian", "Bahasa Indonesia", true, true, true);

        SUPPORTED_LANGUAGES = Collections.unmodifiableList(new ArrayList<>(REGISTRY.values()));
    }

    private LanguageRegistry() {
        // Utility class: prevent instantiation
    }

    private static void register(
            String code,
            String englishName,
            String nativeName,
            boolean speech,
            boolean tts,
            boolean ocr) {
        // English is bundled/baseline ready; others await Phase 3 ML Kit model downloads
        ModelStatus initialStatus = "en".equals(code)
                ? ModelStatus.DOWNLOADED
                : ModelStatus.NOT_DOWNLOADED;
        REGISTRY.put(code, new LanguageItem(
                code, englishName, nativeName, speech, tts, ocr, initialStatus));
    }

    public static List<LanguageItem> getAllSupportedLanguages(boolean includeAutoDetect) {
        if (!includeAutoDetect) {
            return SUPPORTED_LANGUAGES;
        }
        List<LanguageItem> list = new ArrayList<>(SUPPORTED_LANGUAGES.size() + 1);
        list.add(AUTO_LANGUAGE);
        list.addAll(SUPPORTED_LANGUAGES);
        return Collections.unmodifiableList(list);
    }

    public static LanguageItem getByCode(String code) {
        if (AUTO_CODE.equals(code)) {
            return AUTO_LANGUAGE;
        }
        LanguageItem item = REGISTRY.get(code);
        return item != null ? item : REGISTRY.get(DEFAULT_SOURCE_CODE);
    }

    public static List<LanguageItem> search(String query, boolean includeAutoDetect) {
        List<LanguageItem> baseList = getAllSupportedLanguages(includeAutoDetect);
        if (query == null || query.trim().isEmpty()) {
            return baseList;
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<LanguageItem> exactCodeMatches = new ArrayList<>();
        List<LanguageItem> partialMatches = new ArrayList<>();
        for (LanguageItem item : baseList) {
            if (item.getCode().equalsIgnoreCase(normalized)) {
                exactCodeMatches.add(item);
            } else if (item.getEnglishName().toLowerCase(Locale.ROOT).contains(normalized)
                    || item.getNativeName().toLowerCase(Locale.ROOT).contains(normalized)
                    || item.getCode().toLowerCase(Locale.ROOT).contains(normalized)) {
                partialMatches.add(item);
            }
        }
        exactCodeMatches.addAll(partialMatches);
        return exactCodeMatches;
    }

    public static int getSupportedCount() {
        return SUPPORTED_LANGUAGES.size();
    }
}
