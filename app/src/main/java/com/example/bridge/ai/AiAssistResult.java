package com.example.bridge.ai;

import java.util.Collections;
import java.util.List;

/**
 * Structured response from AI Assist covering natural phrasing, formal/informal tones,
 * idiom explanations, cultural notes, and conversation reply suggestions.
 */
public class AiAssistResult {

    private final boolean samplePreview;
    private final String naturalTranslation;
    private final String formalAlternative;
    private final String informalAlternative;
    private final String idiomExplanation;
    private final String culturalContext;
    private final List<String> conversationSuggestions;

    public AiAssistResult(
            boolean samplePreview,
            String naturalTranslation,
            String formalAlternative,
            String informalAlternative,
            String idiomExplanation,
            String culturalContext,
            List<String> conversationSuggestions) {
        this.samplePreview = samplePreview;
        this.naturalTranslation = naturalTranslation;
        this.formalAlternative = formalAlternative;
        this.informalAlternative = informalAlternative;
        this.idiomExplanation = idiomExplanation;
        this.culturalContext = culturalContext;
        this.conversationSuggestions = conversationSuggestions != null
                ? Collections.unmodifiableList(conversationSuggestions)
                : Collections.emptyList();
    }

    public boolean isSamplePreview() {
        return samplePreview;
    }

    public String getNaturalTranslation() {
        return naturalTranslation;
    }

    public String getFormalAlternative() {
        return formalAlternative;
    }

    public String getInformalAlternative() {
        return informalAlternative;
    }

    public String getIdiomExplanation() {
        return idiomExplanation;
    }

    public String getCulturalContext() {
        return culturalContext;
    }

    public List<String> getConversationSuggestions() {
        return conversationSuggestions;
    }
}
