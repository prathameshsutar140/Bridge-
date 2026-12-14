package com.example.bridge.speech;

import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Maps BRIDGE's ISO language codes to BCP-47 locale tags expected by Android SpeechRecognizer
 * and performs explicit per-language Speech/TTS capability checks.
 */
public final class SpeechLocaleMapper {

    private static final Map<String, String> SPEECH_LOCALES;

    static {
        Map<String, String> map = new HashMap<>();
        map.put("en", "en-US");
        map.put("hi", "hi-IN");
        map.put("mr", "mr-IN");
        map.put("gu", "gu-IN");
        map.put("bn", "bn-IN");
        map.put("ta", "ta-IN");
        map.put("te", "te-IN");
        map.put("kn", "kn-IN");
        map.put("ml", "ml-IN");
        map.put("pa", "pa-IN");
        map.put("ur", "ur-PK");
        map.put("es", "es-ES");
        map.put("fr", "fr-FR");
        map.put("de", "de-DE");
        map.put("ar", "ar-SA");
        map.put("pt", "pt-BR");
        map.put("ja", "ja-JP");
        map.put("ko", "ko-KR");
        map.put("zh", "zh-CN");
        map.put("id", "id-ID");
        SPEECH_LOCALES = Collections.unmodifiableMap(map);
    }

    private SpeechLocaleMapper() {
        // Utility class
    }

    /**
     * Returns the BCP-47 speech recognition locale tag for a concrete language code,
     * or null if Auto-Detect or unsupported.
     */
    public static String toSpeechLocaleTag(String languageCode) {
        if (languageCode == null || LanguageRegistry.AUTO_CODE.equals(languageCode)) {
            return null;
        }
        String mapped = SPEECH_LOCALES.get(languageCode);
        return mapped != null ? mapped : languageCode;
    }

    public static boolean isSpeechSupported(String languageCode) {
        if (languageCode == null || LanguageRegistry.AUTO_CODE.equals(languageCode)) {
            return false;
        }
        LanguageItem item = LanguageRegistry.getByCode(languageCode);
        return item != null && !item.isAutoDetect() && item.isSupportsSpeechRecognition();
    }

    public static boolean isTtsSupported(String languageCode) {
        if (languageCode == null || LanguageRegistry.AUTO_CODE.equals(languageCode)) {
            return false;
        }
        LanguageItem item = LanguageRegistry.getByCode(languageCode);
        return item != null && !item.isAutoDetect() && item.isSupportsTts();
    }
}
