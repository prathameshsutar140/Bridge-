package com.example.bridge.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerationConfig;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.type.QuotaExceededException;
import com.google.firebase.ai.type.RequestTimeoutException;
import com.google.firebase.ai.type.Schema;
import com.google.firebase.ai.type.ServerException;
import com.google.firebase.ai.type.ThinkingConfig;
import com.google.firebase.ai.type.ThinkingLevel;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.reactivestreams.Publisher;
import org.reactivestreams.Subscriber;
import org.reactivestreams.Subscription;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Live Firebase AI Logic implementation of {@link AiRepository} using Gemini models
 * with lazy model initialization, explicit thinking levels, structured JSON schema output,
 * streaming responses, and split-timeout failover from gemini-4-hydrogen to gemini-3.5-flash-lite.
 */
public class FirebaseAiRepository implements AiRepository {

    private static final String TAG = "FirebaseAiRepository";
    private static final String PRIMARY_MODEL_NAME = "gemini-4-hydrogen";
    private static final String FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite";
    private static final long PRIMARY_TIMEOUT_MS = 25_000L;
    private static final long FALLBACK_TIMEOUT_MS = 35_000L;

    private static final Pattern TRANSIENT_HTTP_REGEX = Pattern.compile("\\b(?:429|503|504)\\b");
    private static final Pattern NON_TRANSIENT_HTTP_REGEX = Pattern.compile("\\b(?:400|401|403)\\b");
    private static final String[] TRANSIENT_PHRASES = {
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
    };

    private final Context appContext;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    private volatile GenerativeModelFutures primaryModel;
    private volatile GenerativeModelFutures fallbackModel;

    public FirebaseAiRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    private GenerativeModelFutures getPrimaryModel() {
        if (primaryModel == null) {
            synchronized (this) {
                if (primaryModel == null) {
                    // gemini-4-hydrogen rejects MINIMAL; LOW keeps latency low without HTTP 400.
                    primaryModel = createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW);
                }
            }
        }
        return primaryModel;
    }

    private GenerativeModelFutures getFallbackModel() {
        if (fallbackModel == null) {
            synchronized (this) {
                if (fallbackModel == null) {
                    fallbackModel = createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL);
                }
            }
        }
        return fallbackModel;
    }

    private GenerativeModelFutures createModel(String modelName, ThinkingLevel thinkingLevel) {
        ThinkingConfig thinkingConfig = new ThinkingConfig.Builder()
                .setThinkingLevel(thinkingLevel)
                .build();

        GenerationConfig generationConfig = new GenerationConfig.Builder()
                .setResponseMimeType("application/json")
                .setResponseSchema(buildAiSchema())
                .setMaxOutputTokens(4096)
                .setThinkingConfig(thinkingConfig)
                .build();

        Content systemInstruction = new Content.Builder()
                .setRole("system")
                .addText("You are BRIDGE, a helpful multilingual communication assistant. "
                        + "Explain translations clearly for everyday learners and travelers. "
                        + "Provide concise natural phrasing, formal/informal alternatives, "
                        + "idiom breakdowns, respectful cultural notes, and 3 short contextual replies.")
                .build();

        GenerativeModel gm = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel(
                        modelName,
                        generationConfig,
                        Collections.emptyList(),
                        Collections.emptyList(),
                        null,
                        systemInstruction
                );
        return GenerativeModelFutures.from(gm);
    }

    private static Schema buildAiSchema() {
        Map<String, Schema> properties = new HashMap<>();
        properties.put("naturalTranslation",
                Schema.str("Most natural, idiomatic phrasing of the message in the target language."));
        properties.put("formalAlternative",
                Schema.str("Formal or polite phrasing in the target language with a short note."));
        properties.put("informalAlternative",
                Schema.str("Casual or friendly phrasing in the target language with a short note."));
        properties.put("idiomExplanation",
                Schema.str("Clear explanation of idioms, figurative words, or tricky grammar; state clearly if literal."));
        properties.put("culturalContext",
                Schema.str("Helpful cultural etiquette, honorific, or social register context."));
        properties.put("conversationSuggestions", Schema.array(
                Schema.str("Short, natural conversational follow-up reply."),
                "Three helpful contextual reply suggestions."
        ));
        return Schema.obj(properties);
    }

    @Override
    public void analyzeTranslation(
            String sourceText,
            String translatedText,
            String sourceLanguageCode,
            String targetLanguageCode,
            AiAssistCallback callback) {
        if (!NetworkUtils.isOnline(appContext)) {
            mainHandler.post(() -> callback.onError(appContext.getString(R.string.ai_offline_error)));
            return;
        }
        String srcTrimmed = sourceText != null ? sourceText.trim() : "";
        String tgtTrimmed = translatedText != null ? translatedText.trim() : "";
        if (srcTrimmed.isEmpty()) {
            mainHandler.post(() -> callback.onError(
                    appContext.getString(R.string.ai_empty_phrase_error)));
            return;
        }

        executorService.execute(() -> {
            LanguageItem srcLang = LanguageRegistry.getByCode(sourceLanguageCode);
            LanguageItem tgtLang = LanguageRegistry.getByCode(targetLanguageCode);
            String promptText = buildTranslationPrompt(
                    srcTrimmed,
                    tgtTrimmed,
                    srcLang.getEnglishName(),
                    tgtLang.getEnglishName()
            );
            runStructuredPrompt(promptText, callback);
        });
    }

    @Override
    public void suggestConversationReplies(
            String latestMessageText,
            String speakerALangCode,
            String speakerBLangCode,
            AiAssistCallback callback) {
        if (!NetworkUtils.isOnline(appContext)) {
            mainHandler.post(() -> callback.onError(appContext.getString(R.string.ai_offline_error)));
            return;
        }

        executorService.execute(() -> {
            LanguageItem langA = LanguageRegistry.getByCode(speakerALangCode);
            LanguageItem langB = LanguageRegistry.getByCode(speakerBLangCode);
            String contextSnippet = (latestMessageText != null && !latestMessageText.trim().isEmpty())
                    ? latestMessageText.trim()
                    : "Starting a polite introductory conversation";
            String promptText = buildConversationPrompt(
                    contextSnippet,
                    langA.getEnglishName(),
                    langB.getEnglishName()
            );
            runStructuredPrompt(promptText, callback);
        });
    }

    public static String buildTranslationPrompt(
            String sourceText,
            String translatedText,
            String sourceLanguageName,
            String targetLanguageName) {
        return "Analyze this translation from " + sourceLanguageName
                + " to " + targetLanguageName + ".\n"
                + "Source text: \"" + sourceText + "\"\n"
                + "Current translation: \"" + translatedText + "\"\n\n"
                + "Return natural phrasing in " + targetLanguageName
                + ", formal and informal alternatives in " + targetLanguageName
                + " (with brief English explanations), any idioms or difficult expressions explained in English, "
                + "cultural context in English, and 3 short follow-up replies in "
                + sourceLanguageName + " or " + targetLanguageName + ".";
    }

    public static String buildConversationPrompt(
            String contextSnippet,
            String speakerALangName,
            String speakerBLangName) {
        return "You are assisting a two-person live conversation between Speaker A ("
                + speakerALangName + ") and Speaker B (" + speakerBLangName + ").\n"
                + "Latest message context: \"" + contextSnippet + "\"\n\n"
                + "Provide guidance in English on natural phrasing, formal/informal tone, idioms, "
                + "and cultural etiquette for this exchange, and in conversationSuggestions provide "
                + "3 short, natural replies in " + speakerALangName
                + " that Speaker A can tap to send immediately.";
    }

    private void runStructuredPrompt(String promptText, AiAssistCallback callback) {
        Content prompt = new Content.Builder()
                .setRole("user")
                .addText(promptText)
                .build();

        try {
            String rawJson = executeWithFailover(prompt);
            if (rawJson == null || rawJson.trim().isEmpty()) {
                mainHandler.post(() -> callback.onError("Gemini returned an empty response."));
                return;
            }
            AiAssistResult parsed = parseAiAssistJson(rawJson);
            mainHandler.post(() -> callback.onSuccess(parsed));
        } catch (TimeoutException e) {
            Log.e(TAG, "Gemini AI request timed out after fallback attempt", e);
            mainHandler.post(() -> callback.onError(
                    "AI request timed out. Please try again."));
        } catch (Exception e) {
            Log.e(TAG, "Firebase AI generation failed", e);
            String msg = e.getLocalizedMessage();
            if (msg == null || msg.trim().isEmpty()) {
                msg = "Unable to reach Gemini AI right now. Please try again.";
            }
            String finalMsg = msg;
            mainHandler.post(() -> callback.onError(finalMsg));
        }
    }

    private String executeWithFailover(Content prompt) throws Exception {
        try {
            return streamWithTimeout(getPrimaryModel(), prompt, PRIMARY_TIMEOUT_MS);
        } catch (Exception primaryError) {
            if (!isTransientError(primaryError)) {
                throw primaryError;
            }
            Log.w(TAG, "Primary model failed transiently; failing over to " + FALLBACK_MODEL_NAME, primaryError);
        }
        return streamWithTimeout(getFallbackModel(), prompt, FALLBACK_TIMEOUT_MS);
    }

    private String streamWithTimeout(
            GenerativeModelFutures model,
            Content prompt,
            long timeoutMs) throws Exception {
        CompletableFuture<String> future = new CompletableFuture<>();
        AtomicReference<Subscription> subscriptionRef = new AtomicReference<>();
        StringBuilder buffer = new StringBuilder();

        Publisher<GenerateContentResponse> publisher = model.generateContentStream(prompt);
        publisher.subscribe(new Subscriber<>() {
            @Override
            public void onSubscribe(Subscription s) {
                subscriptionRef.set(s);
                s.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(GenerateContentResponse chunk) {
                if (chunk != null) {
                    String delta = chunk.getText();
                    if (delta != null && !delta.isEmpty()) {
                        buffer.append(delta);
                    }
                }
            }

            @Override
            public void onError(Throwable t) {
                future.completeExceptionally(t);
            }

            @Override
            public void onComplete() {
                future.complete(buffer.toString());
            }
        });

        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            Subscription sub = subscriptionRef.get();
            if (sub != null) {
                sub.cancel();
            }
            throw timeout;
        } catch (ExecutionException exec) {
            Throwable cause = exec.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new RuntimeException(cause);
        }
    }

    /**
     * Checks whether a failure is transient (timeout, 429 quota, 503/504 overload)
     * and safe for model failover. App Check / 400 / 401 / 403 errors are never retried.
     */
    public static boolean isTransientError(Throwable error) {
        if (error == null) {
            return false;
        }
        Throwable cause = error instanceof ExecutionException && error.getCause() != null
                ? error.getCause()
                : error;
        if (cause instanceof TimeoutException
                || cause instanceof RequestTimeoutException
                || cause instanceof QuotaExceededException) {
            return true;
        }
        if (cause instanceof ServerException) {
            String msg = cause.getMessage() != null
                    ? cause.getMessage().toLowerCase(Locale.US)
                    : "";
            if (msg.contains("app check") || NON_TRANSIENT_HTTP_REGEX.matcher(msg).find()) {
                return false;
            }
            if (TRANSIENT_HTTP_REGEX.matcher(msg).find()) {
                return true;
            }
            for (String phrase : TRANSIENT_PHRASES) {
                if (msg.contains(phrase)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Parses raw structured JSON emitted by Gemini into {@link AiAssistResult} without regex stripping.
     */
    public static AiAssistResult parseAiAssistJson(String rawJson) throws JSONException {
        JSONObject json = new JSONObject(rawJson);
        String natural = json.optString("naturalTranslation", "");
        String formal = json.optString("formalAlternative", "");
        String informal = json.optString("informalAlternative", "");
        String idioms = json.optString("idiomExplanation", "");
        String culture = json.optString("culturalContext", "");

        List<String> suggestions = new ArrayList<>();
        JSONArray array = json.optJSONArray("conversationSuggestions");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                String item = array.optString(i, "").trim();
                if (!item.isEmpty()) {
                    suggestions.add(item);
                }
            }
        }

        return new AiAssistResult(
                false,
                natural,
                formal,
                informal,
                idioms,
                culture,
                suggestions
        );
    }
}
