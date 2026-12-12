package com.example.bridge.speech;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/**
 * Lightweight lifecycle-aware Android TextToSpeech helper for playing translated text.
 * Checks language availability explicitly rather than assuming all languages have TTS voices.
 */
public class TtsHelper implements TextToSpeech.OnInitListener {

    public interface TtsStatusListener {
        void onTtsUnavailable(String reason);
    }

    private final TextToSpeech tts;
    private boolean initialized = false;

    public TtsHelper(Context context) {
        this.tts = new TextToSpeech(context.getApplicationContext(), this);
    }

    @Override
    public void onInit(int status) {
        initialized = (status == TextToSpeech.SUCCESS);
    }

    public void speak(String text, String languageCode, TtsStatusListener listener) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        if (!initialized) {
            if (listener != null) {
                listener.onTtsUnavailable("Text-to-Speech engine is still initializing or unavailable.");
            }
            return;
        }

        Locale locale = Locale.forLanguageTag(languageCode);
        int availability = tts.isLanguageAvailable(locale);
        if (availability == TextToSpeech.LANG_MISSING_DATA
                || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (listener != null) {
                listener.onTtsUnavailable("TTS voice is not installed on this device for " + locale.getDisplayLanguage() + ".");
            }
            return;
        }

        tts.setLanguage(locale);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bridge_tts_utterance");
    }

    public void stop() {
        if (initialized) {
            tts.stop();
        }
    }

    public void shutdown() {
        tts.stop();
        tts.shutdown();
        initialized = false;
    }
}
