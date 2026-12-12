package com.example.bridge.translator;

import android.content.Context;

import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.List;
import java.util.Locale;

/**
 * On-device translation engine powered by Google ML Kit Language Identification
 * and ML Kit Translation.
 *
 * <p>Uses lazy initialization for LanguageIdentifier so native libraries are only loaded
 * when Auto-Detect is used, prefers offline execution whenever models are already
 * downloaded, and guards async callbacks against premature release.
 */
public class MlKitTranslationEngine implements TranslationEngine {

    public static final int MAX_INPUT_CHARACTERS = 5000;
    public static final String ENGINE_OFFLINE = "ML Kit On-Device (Offline)";
    public static final String ENGINE_DOWNLOADED = "ML Kit On-Device";

    private final Context appContext;
    private LanguageIdentifier languageIdentifier;
    private Translator activeTranslator;
    private boolean released = false;

    public MlKitTranslationEngine(Context context) {
        this.appContext = context.getApplicationContext();
    }

    private LanguageIdentifier getOrCreateLanguageIdentifier() {
        if (languageIdentifier == null) {
            languageIdentifier = LanguageIdentification.getClient();
        }
        return languageIdentifier;
    }

    @Override
    public String getEngineName() {
        return ENGINE_OFFLINE;
    }

    @Override
    public void translate(
            String text,
            String sourceCode,
            String targetCode,
            boolean allowModelDownload,
            TranslationCallback callback) {
        if (released) {
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            callback.onError(new TranslationError(
                    TranslationError.Type.EMPTY_INPUT,
                    "Please enter some text to translate."));
            return;
        }

        String trimmed = text.trim();
        if (trimmed.length() > MAX_INPUT_CHARACTERS) {
            callback.onError(new TranslationError(
                    TranslationError.Type.INPUT_TOO_LONG,
                    "Input exceeds " + MAX_INPUT_CHARACTERS + " characters. Please shorten it."));
            return;
        }

        if (LanguageRegistry.AUTO_CODE.equals(sourceCode)) {
            callback.onStatusUpdate("Detecting source language…");
            getOrCreateLanguageIdentifier().identifyLanguage(trimmed)
                    .addOnSuccessListener(identifiedTag -> {
                        if (released) {
                            return;
                        }
                        if (identifiedTag == null || "und".equalsIgnoreCase(identifiedTag)) {
                            callback.onError(new TranslationError(
                                    TranslationError.Type.LANGUAGE_DETECTION_FAILED,
                                    "Could not automatically detect the language. Please choose the source language manually."));
                            return;
                        }
                        String normalized = normalizeLanguageTag(identifiedTag);
                        proceedWithResolvedSource(
                                trimmed, normalized, targetCode, true, allowModelDownload, callback);
                    })
                    .addOnFailureListener(e -> {
                        if (!released) {
                            callback.onError(new TranslationError(
                                    TranslationError.Type.LANGUAGE_DETECTION_FAILED,
                                    "Language detection failed: " + safeMessage(e)));
                        }
                    });
        } else {
            proceedWithResolvedSource(
                    trimmed, sourceCode, targetCode, false, allowModelDownload, callback);
        }
    }

    private void proceedWithResolvedSource(
            String text,
            String sourceCode,
            String targetCode,
            boolean autoDetected,
            boolean allowModelDownload,
            TranslationCallback callback) {
        if (released) {
            return;
        }
        String mlSource = TranslateLanguage.fromLanguageTag(sourceCode);
        String mlTarget = TranslateLanguage.fromLanguageTag(targetCode);

        if (mlSource == null || mlTarget == null) {
            callback.onError(new TranslationError(
                    TranslationError.Type.UNSUPPORTED_LANGUAGE_PAIR,
                    "This language pair (" + sourceCode + " → " + targetCode
                            + ") is not supported by on-device ML Kit translation."));
            return;
        }

        if (mlSource.equals(mlTarget)) {
            callback.onSuccess(new TranslationResult(
                    text,
                    text,
                    sourceCode,
                    targetCode,
                    autoDetected,
                    "Direct Match (Same Language)"));
            return;
        }

        callback.onStatusUpdate("Checking on-device language models…");

        RemoteModelManager modelManager = RemoteModelManager.getInstance();
        TranslateRemoteModel sourceModel = new TranslateRemoteModel.Builder(mlSource).build();
        TranslateRemoteModel targetModel = new TranslateRemoteModel.Builder(mlTarget).build();

        Tasks.<Boolean>whenAllSuccess(
                        modelManager.isModelDownloaded(sourceModel),
                        modelManager.isModelDownloaded(targetModel))
                .addOnSuccessListener(results -> {
                    if (released) {
                        return;
                    }
                    boolean sourceReady = isTrue(results, 0);
                    boolean targetReady = isTrue(results, 1);
                    boolean bothOfflineReady = sourceReady && targetReady;

                    if (!bothOfflineReady && !NetworkUtils.isOnline(appContext)) {
                        callback.onError(new TranslationError(
                                TranslationError.Type.NO_INTERNET,
                                "Offline model is not downloaded yet and no internet connection is available. Connect to download language packs."));
                        return;
                    }

                    if (!bothOfflineReady && !allowModelDownload) {
                        callback.onError(new TranslationError(
                                TranslationError.Type.MODEL_UNAVAILABLE,
                                "Required language model is not downloaded on this device."));
                        return;
                    }

                    runTranslator(
                            text,
                            sourceCode,
                            targetCode,
                            mlSource,
                            mlTarget,
                            autoDetected,
                            bothOfflineReady,
                            callback);
                })
                .addOnFailureListener(e -> {
                    if (!released) {
                        callback.onError(new TranslationError(
                                TranslationError.Type.TRANSLATION_FAILED,
                                "Unable to check model availability: " + safeMessage(e)));
                    }
                });
    }

    private void runTranslator(
            String text,
            String sourceCode,
            String targetCode,
            String mlSource,
            String mlTarget,
            boolean autoDetected,
            boolean bothOfflineReady,
            TranslationCallback callback) {
        if (released) {
            return;
        }
        closeActiveTranslator();

        TranslatorOptions options = new TranslatorOptions.Builder()
                .setSourceLanguage(mlSource)
                .setTargetLanguage(mlTarget)
                .build();
        final Translator translator = Translation.getClient(options);
        activeTranslator = translator;

        if (bothOfflineReady) {
            callback.onStatusUpdate("Translating offline…");
            translator.translate(text)
                    .addOnSuccessListener(translated -> {
                        if (!released && activeTranslator == translator) {
                            callback.onSuccess(new TranslationResult(
                                    text,
                                    translated,
                                    sourceCode,
                                    targetCode,
                                    autoDetected,
                                    ENGINE_OFFLINE));
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (!released && activeTranslator == translator) {
                            callback.onError(new TranslationError(
                                    TranslationError.Type.TRANSLATION_FAILED,
                                    "Translation failed: " + safeMessage(e)));
                        }
                    });
            return;
        }

        callback.onStatusUpdate("Downloading required language model…");
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener(unused -> {
                    if (released || activeTranslator != translator) {
                        return;
                    }
                    callback.onStatusUpdate("Translating…");
                    translator.translate(text)
                            .addOnSuccessListener(translated -> {
                                if (!released && activeTranslator == translator) {
                                    callback.onSuccess(new TranslationResult(
                                            text,
                                            translated,
                                            sourceCode,
                                            targetCode,
                                            autoDetected,
                                            ENGINE_DOWNLOADED));
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (!released && activeTranslator == translator) {
                                    callback.onError(new TranslationError(
                                            TranslationError.Type.TRANSLATION_FAILED,
                                            "Translation failed: " + safeMessage(e)));
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    if (!released && activeTranslator == translator) {
                        callback.onError(new TranslationError(
                                TranslationError.Type.MODEL_DOWNLOAD_FAILED,
                                "Language model download failed. Check your connection and try again."));
                    }
                });
    }

    private String normalizeLanguageTag(String tag) {
        String lower = tag.toLowerCase(Locale.ROOT);
        if (lower.startsWith("zh")) {
            return "zh";
        }
        int dashIndex = lower.indexOf('-');
        return dashIndex > 0 ? lower.substring(0, dashIndex) : lower;
    }

    private boolean isTrue(List<Boolean> list, int index) {
        return list != null && index < list.size() && Boolean.TRUE.equals(list.get(index));
    }

    private String safeMessage(Exception e) {
        return e != null && e.getMessage() != null ? e.getMessage() : "Unexpected error";
    }

    private void closeActiveTranslator() {
        if (activeTranslator != null) {
            activeTranslator.close();
            activeTranslator = null;
        }
    }

    @Override
    public void release() {
        released = true;
        closeActiveTranslator();
        if (languageIdentifier != null) {
            languageIdentifier.close();
            languageIdentifier = null;
        }
    }
}
