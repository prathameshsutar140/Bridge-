package com.example.bridge.speech;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Lifecycle-aware wrapper around Android's SpeechRecognizer.
 * Streams audio ephemerally without saving any audio files to disk.
 */
public class SpeechRecognitionHelper {

    // API 31+ SpeechRecognizer error constants defined cleanly for minSdk 24 compatibility.
    private static final int ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT = 12;
    private static final int ERROR_LANGUAGE_UNAVAILABLE_COMPAT = 13;

    public interface SpeechCallback {
        void onReadyForSpeech();

        void onRmsChanged(float rmsdB);

        void onPartialResult(String partialText);

        void onFinalResult(String recognizedText);

        void onError(int errorCode, String errorMessage);

        void onListeningStopped();
    }

    private final Context appContext;
    private SpeechRecognizer speechRecognizer;
    private SpeechCallback activeCallback;
    private boolean isListening = false;

    public SpeechRecognitionHelper(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public boolean isRecognitionAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(appContext);
    }

    public boolean isListening() {
        return isListening;
    }

    public void startListening(String languageCode, SpeechCallback callback) {
        if (!isRecognitionAvailable()) {
            if (callback != null) {
                callback.onError(
                        SpeechRecognizer.ERROR_CLIENT,
                        "Speech recognition service is not installed or enabled on this device."
                );
            }
            return;
        }

        String localeTag = SpeechLocaleMapper.toSpeechLocaleTag(languageCode);
        if (localeTag == null || !SpeechLocaleMapper.isSpeechSupported(languageCode)) {
            if (callback != null) {
                callback.onError(
                        ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT,
                        "Please select a specific spoken language (Auto-Detect is not supported for voice input)."
                );
            }
            return;
        }

        stopListeningInternal();
        this.activeCallback = callback;

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext);
            speechRecognizer.setRecognitionListener(createListener());
        }

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.getPackageName());

        try {
            isListening = true;
            speechRecognizer.startListening(intent);
        } catch (SecurityException se) {
            isListening = false;
            if (activeCallback != null) {
                activeCallback.onError(
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
                        "Microphone permission is required for voice recognition."
                );
            }
        } catch (Exception ex) {
            isListening = false;
            if (activeCallback != null) {
                activeCallback.onError(
                        SpeechRecognizer.ERROR_CLIENT,
                        "Unable to start microphone listener: " + ex.getMessage()
                );
            }
        }
    }

    public void stopListening() {
        if (speechRecognizer != null && isListening) {
            try {
                speechRecognizer.stopListening();
            } catch (Exception ignored) {
            }
        }
    }

    public void cancel() {
        isListening = false;
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (Exception ignored) {
            }
        }
        if (activeCallback != null) {
            activeCallback.onListeningStopped();
        }
    }

    private void stopListeningInternal() {
        if (speechRecognizer != null && isListening) {
            isListening = false;
            try {
                speechRecognizer.cancel();
            } catch (Exception ignored) {
            }
        }
    }

    public void destroy() {
        isListening = false;
        activeCallback = null;
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
    }

    private RecognitionListener createListener() {
        return new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                if (activeCallback != null) {
                    activeCallback.onReadyForSpeech();
                }
            }

            @Override
            public void onBeginningOfSpeech() {
            }

            @Override
            public void onRmsChanged(float rmsdB) {
                if (activeCallback != null) {
                    activeCallback.onRmsChanged(rmsdB);
                }
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
                isListening = false;
                if (activeCallback != null) {
                    activeCallback.onListeningStopped();
                }
            }

            @Override
            public void onError(int error) {
                isListening = false;
                if (activeCallback != null) {
                    activeCallback.onError(error, mapErrorCode(error));
                }
            }

            @Override
            public void onResults(Bundle results) {
                isListening = false;
                String best = extractFirstResult(results);
                if (activeCallback != null) {
                    if (best.isEmpty()) {
                        activeCallback.onError(
                                SpeechRecognizer.ERROR_NO_MATCH,
                                mapErrorCode(SpeechRecognizer.ERROR_NO_MATCH)
                        );
                    } else {
                        activeCallback.onFinalResult(best);
                    }
                }
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                String partial = extractFirstResult(partialResults);
                if (!partial.isEmpty() && activeCallback != null) {
                    activeCallback.onPartialResult(partial);
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        };
    }

    private String extractFirstResult(Bundle bundle) {
        if (bundle == null) {
            return "";
        }
        ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
            return matches.get(0).trim();
        }
        return "";
    }

    public static String mapErrorCode(int errorCode) {
        switch (errorCode) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Audio capture error. Check that no other app is using the microphone.";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Speech recognizer client interrupted. Tap Retry to listen again.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Microphone permission is required. Please grant audio access.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Speech recognition network error. Check your connection or device offline voice pack.";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Could not catch clear speech. Speak closer to the mic and tap Retry.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Speech service is busy right now. Please wait a moment and tap Retry.";
            case SpeechRecognizer.ERROR_SERVER:
                return "Speech service returned an error. Tap Retry to try again.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "No speech detected before timeout. Tap Retry when ready to speak.";
            case ERROR_LANGUAGE_NOT_SUPPORTED_COMPAT:
                return "This language's speech recognizer is not supported on this device.";
            case ERROR_LANGUAGE_UNAVAILABLE_COMPAT:
                return "Speech data for this language is not downloaded in Android Voice settings yet.";
            default:
                return "Voice recognition could not complete (code " + errorCode + "). Tap Retry.";
        }
    }
}
