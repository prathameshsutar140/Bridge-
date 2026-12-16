package com.example.bridge.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sample preview implementation of {@link AiRepository} used when Firebase AI Logic
 * is not enabled. Enforces online-only checks and returns clearly labeled sample previews
 * without calling any external Gemini REST API or embedding an API key.
 */
public class PlaceholderAiRepository implements AiRepository {

    private final Context appContext;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    public PlaceholderAiRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public void analyzeTranslation(
            String sourceText,
            String translatedText,
            String sourceLanguageCode,
            String targetLanguageCode,
            AiAssistCallback callback) {
        if (!NetworkUtils.isOnline(appContext)) {
            mainHandler.post(() -> callback.onError(
                    appContext.getString(R.string.ai_offline_error)));
            return;
        }
        String srcTrimmed = sourceText != null ? sourceText.trim() : "";
        String tgtTrimmed = translatedText != null ? translatedText.trim() : "";
        if (srcTrimmed.isEmpty()) {
            mainHandler.post(() -> callback.onError("Translate a phrase first to inspect AI context."));
            return;
        }

        executorService.execute(() -> {
            LanguageItem srcLang = LanguageRegistry.getByCode(sourceLanguageCode);
            LanguageItem tgtLang = LanguageRegistry.getByCode(targetLanguageCode);
            AiAssistResult sample = buildSampleTranslationPreview(
                    srcTrimmed,
                    tgtTrimmed,
                    srcLang.getEnglishName(),
                    tgtLang.getEnglishName()
            );
            mainHandler.post(() -> callback.onSuccess(sample));
        });
    }

    @Override
    public void suggestConversationReplies(
            String latestMessageText,
            String speakerALangCode,
            String speakerBLangCode,
            AiAssistCallback callback) {
        if (!NetworkUtils.isOnline(appContext)) {
            mainHandler.post(() -> callback.onError(
                    appContext.getString(R.string.ai_offline_error)));
            return;
        }

        executorService.execute(() -> {
            LanguageItem langA = LanguageRegistry.getByCode(speakerALangCode);
            LanguageItem langB = LanguageRegistry.getByCode(speakerBLangCode);
            String contextSnippet = (latestMessageText != null && !latestMessageText.trim().isEmpty())
                    ? latestMessageText.trim()
                    : "starting a polite greeting";

            AiAssistResult sample = buildSampleConversationPreview(
                    contextSnippet,
                    langA.getEnglishName(),
                    langB.getEnglishName()
            );
            mainHandler.post(() -> callback.onSuccess(sample));
        });
    }

    /**
     * Pure-Java builder creating clearly labeled sample preview insights.
     */
    public static AiAssistResult buildSampleTranslationPreview(
            String sourceText,
            String translatedText,
            String sourceLanguageName,
            String targetLanguageName) {
        String baseDisplay = translatedText.isEmpty() ? sourceText : translatedText;

        String natural = "[Sample Preview] Natural " + targetLanguageName
                + " phrasing for \"" + sourceText + "\": " + baseDisplay;
        String formal = "[Sample Preview] Polite/formal " + targetLanguageName
                + " register suitable for teachers, elders, or offices.";
        String informal = "[Sample Preview] Casual/friendly " + targetLanguageName
                + " phrasing suitable for peers and family.";
        String idiom = "[Sample Preview] Breaks down figurative expressions or multi-word phrases from "
                + sourceLanguageName + " so literal word-for-word mistakes are avoided.";
        String culture = "[Sample Preview] Highlights respectful pronouns, greetings, and tone etiquette in "
                + targetLanguageName + "-speaking communities (connect Firebase AI Logic for live Gemini analysis).";
        List<String> suggestions = Arrays.asList(
                "Could you please repeat that slowly?",
                "Thank you, that makes sense.",
                "Nice to meet you!"
        );

        return new AiAssistResult(
                true, natural, formal, informal, idiom, culture, suggestions);
    }

    /**
     * Pure-Java builder creating clearly labeled sample conversation reply suggestions.
     */
    public static AiAssistResult buildSampleConversationPreview(
            String latestSnippet,
            String speakerALangName,
            String speakerBLangName) {
        String natural = "[Sample Preview] Context-aware suggestions for "
                + speakerALangName + " ↔ " + speakerBLangName
                + " based on: \"" + latestSnippet + "\"";
        String formal = "[Sample Preview] Formal reply tone ready to translate and speak.";
        String informal = "[Sample Preview] Friendly conversational reply tone.";
        String idiom = "[Sample Preview] Enable Firebase AI Logic to receive live Gemini idiom & tone analysis.";
        String culture = "[Sample Preview] Choose any quick reply below to copy or test in Live Conversation.";
        List<String> suggestions = Arrays.asList(
                "Yes, I understand. Please continue.",
                "Could you help me find the nearest station?",
                "Thank you very much for your help!"
        );

        return new AiAssistResult(
                true, natural, formal, informal, idiom, culture, suggestions);
    }
}
