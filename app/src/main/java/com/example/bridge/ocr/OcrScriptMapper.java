package com.example.bridge.ocr;

import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;

/**
 * Maps BRIDGE source language codes to Google ML Kit on-device OCR scripts.
 * Avoids assuming all scripts have equal on-device OCR support.
 */
public final class OcrScriptMapper {

    public enum OcrScript {
        LATIN("Latin OCR"),
        DEVANAGARI("Devanagari OCR"),
        CHINESE("Chinese OCR"),
        JAPANESE("Japanese OCR"),
        KOREAN("Korean OCR"),
        UNSUPPORTED_ON_DEVICE("Latin Fallback (Script Unsupported On-Device)");

        private final String displayLabel;

        OcrScript(String displayLabel) {
            this.displayLabel = displayLabel;
        }

        public String getDisplayLabel() {
            return displayLabel;
        }
    }

    private OcrScriptMapper() {
        // Utility class
    }

    public static OcrScript resolveScript(String languageCode) {
        if (languageCode == null || LanguageRegistry.AUTO_CODE.equals(languageCode)) {
            return OcrScript.LATIN;
        }
        switch (languageCode) {
            case "hi":
            case "mr":
                return OcrScript.DEVANAGARI;
            case "zh":
                return OcrScript.CHINESE;
            case "ja":
                return OcrScript.JAPANESE;
            case "ko":
                return OcrScript.KOREAN;
            case "en":
            case "es":
            case "fr":
            case "de":
            case "pt":
            case "id":
                return OcrScript.LATIN;
            default:
                LanguageItem item = LanguageRegistry.getByCode(languageCode);
                return item.isSupportsOnDeviceOcr()
                        ? OcrScript.LATIN
                        : OcrScript.UNSUPPORTED_ON_DEVICE;
        }
    }

    public static boolean isScriptSupportedOnDevice(String languageCode) {
        return resolveScript(languageCode) != OcrScript.UNSUPPORTED_ON_DEVICE;
    }
}
