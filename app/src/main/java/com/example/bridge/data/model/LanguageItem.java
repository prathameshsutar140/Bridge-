package com.example.bridge.data.model;

/**
 * Immutable data model representing a supported language in BRIDGE.
 *
 * <p>Each language explicitly tracks its capabilities (Speech Recognition, Text-to-Speech,
 * and Optical Character Recognition) rather than assuming all languages behave identically.
 */
public class LanguageItem {

    public enum ModelStatus {
        AUTO_DETECT,
        NOT_DOWNLOADED,
        DOWNLOADED
    }

    private final String code;
    private final String englishName;
    private final String nativeName;
    private final boolean supportsSpeechRecognition;
    private final boolean supportsTts;
    private final boolean supportsOnDeviceOcr;
    private final ModelStatus modelStatus;

    public LanguageItem(
            String code,
            String englishName,
            String nativeName,
            boolean supportsSpeechRecognition,
            boolean supportsTts,
            boolean supportsOnDeviceOcr,
            ModelStatus modelStatus) {
        this.code = code;
        this.englishName = englishName;
        this.nativeName = nativeName;
        this.supportsSpeechRecognition = supportsSpeechRecognition;
        this.supportsTts = supportsTts;
        this.supportsOnDeviceOcr = supportsOnDeviceOcr;
        this.modelStatus = modelStatus;
    }

    public String getCode() {
        return code;
    }

    public String getEnglishName() {
        return englishName;
    }

    public String getNativeName() {
        return nativeName;
    }

    public boolean isSupportsSpeechRecognition() {
        return supportsSpeechRecognition;
    }

    public boolean isSupportsTts() {
        return supportsTts;
    }

    public boolean isSupportsOnDeviceOcr() {
        return supportsOnDeviceOcr;
    }

    public ModelStatus getModelStatus() {
        return modelStatus;
    }

    public boolean isAutoDetect() {
        return "auto".equals(code);
    }
}
