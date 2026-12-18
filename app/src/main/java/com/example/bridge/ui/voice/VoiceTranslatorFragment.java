package com.example.bridge.ui.voice;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.speech.SpeechLocaleMapper;
import com.example.bridge.speech.SpeechRecognitionHelper;
import com.example.bridge.speech.TtsHelper;
import com.example.bridge.translator.TranslationResult;
import com.example.bridge.ui.ai.AiAssistBottomSheet;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentVoiceTranslatorBinding;

/**
 * Voice Translator screen integrating Android SpeechRecognizer, runtime RECORD_AUDIO permission,
 * live partial transcription, ML Kit translation, and TextToSpeech playback.
 */
public class VoiceTranslatorFragment extends Fragment {

    private FragmentVoiceTranslatorBinding binding;
    private BridgeViewModel sharedViewModel;
    private VoiceTranslatorViewModel voiceViewModel;
    private SpeechRecognitionHelper speechHelper;
    private TtsHelper ttsHelper;
    private String lastAutoSpokenText = "";

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                updateCapabilityAndPermissionBanner();
                if (Boolean.TRUE.equals(isGranted)) {
                    beginVoiceRecognition();
                } else {
                    voiceViewModel.onSpeechError(getString(R.string.voice_mic_permission_needed));
                }
            });

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentVoiceTranslatorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);
        voiceViewModel = new ViewModelProvider(this).get(VoiceTranslatorViewModel.class);
        speechHelper = new SpeechRecognitionHelper(requireContext());
        ttsHelper = new TtsHelper(requireContext());

        setupLanguagePickerListener();
        observeViewModels();
        setupListeners();
        updateCapabilityAndPermissionBanner();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            boolean aiEnabled = new BridgePreferences(requireContext()).isAiAssistEnabled();
            binding.btnVoiceAiAssist.setVisibility(aiEnabled ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (speechHelper != null && speechHelper.isListening()) {
            speechHelper.cancel();
        }
        if (ttsHelper != null) {
            ttsHelper.stop();
        }
    }

    private void setupLanguagePickerListener() {
        getChildFragmentManager().setFragmentResultListener(
                LanguagePickerBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> {
                    String code = result.getString(LanguagePickerBottomSheet.RESULT_CODE);
                    boolean isSource = result.getBoolean(LanguagePickerBottomSheet.RESULT_IS_SOURCE);
                    if (code != null) {
                        if (isSource) {
                            sharedViewModel.setSourceLanguage(code);
                        } else {
                            sharedViewModel.setTargetLanguage(code);
                        }
                    }
                }
        );
    }

    private void observeViewModels() {
        sharedViewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvVoiceSourceName.setText(item.getEnglishName());
            updateCapabilityAndPermissionBanner();
        });

        sharedViewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvVoiceTargetName.setText(item.getEnglishName());
            updateCapabilityAndPermissionBanner();
        });

        voiceViewModel.getAutoSpeak().observe(getViewLifecycleOwner(), enabled ->
                binding.switchVoiceAutoSpeak.setChecked(Boolean.TRUE.equals(enabled)));

        voiceViewModel.getTranscript().observe(getViewLifecycleOwner(), text -> {
            String current = binding.etVoiceTranscript.getText() != null
                    ? binding.etVoiceTranscript.getText().toString()
                    : "";
            if (text != null && !text.equals(current)) {
                binding.etVoiceTranscript.setText(text);
                binding.etVoiceTranscript.setSelection(text.length());
            }
        });

        voiceViewModel.getVoiceState().observe(getViewLifecycleOwner(), state -> {
            boolean listening = state == VoiceTranslatorViewModel.VoiceState.LISTENING;
            boolean translating = state == VoiceTranslatorViewModel.VoiceState.TRANSLATING;

            binding.btnVoiceStart.setEnabled(!listening && !translating);
            binding.btnVoiceStop.setEnabled(listening);
            binding.btnVoiceRetry.setEnabled(!translating);
            binding.progressVoiceLevel.setVisibility(listening ? View.VISIBLE : View.INVISIBLE);

            if (listening) {
                binding.btnVoiceMic.setBackgroundResource(R.drawable.bg_icon_circle_violet);
                binding.tvVoiceMicStatus.setText(R.string.voice_listening_status);
            } else if (translating) {
                binding.btnVoiceMic.setBackgroundResource(R.drawable.bg_icon_circle_cyan);
                String status = voiceViewModel.getStatusMessage().getValue();
                binding.tvVoiceMicStatus.setText(
                        status != null ? status : getString(R.string.voice_translating_status));
            } else {
                binding.btnVoiceMic.setBackgroundResource(R.drawable.bg_icon_circle_cyan);
                binding.tvVoiceMicStatus.setText(R.string.voice_tap_to_speak);
            }
        });

        voiceViewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err == null || err.isEmpty()) {
                binding.cardVoiceError.setVisibility(View.GONE);
            } else {
                binding.cardVoiceError.setVisibility(View.VISIBLE);
                binding.tvVoiceError.setText(err);
            }
        });

        voiceViewModel.getResult().observe(getViewLifecycleOwner(), res -> {
            if (res == null) {
                binding.cardVoiceResult.setVisibility(View.GONE);
                return;
            }
            binding.cardVoiceResult.setVisibility(View.VISIBLE);
            binding.tvVoiceTranslatedResult.setText(res.getTranslatedText());
            binding.tvVoiceEngineUsed.setText(getString(R.string.text_engine_format, res.getEngineUsed()));

            boolean autoSpeakEnabled = Boolean.TRUE.equals(voiceViewModel.getAutoSpeak().getValue());
            String spokenKey = res.getTargetCode() + ":" + res.getTranslatedText();
            if (autoSpeakEnabled
                    && SpeechLocaleMapper.isTtsSupported(res.getTargetCode())
                    && !spokenKey.equals(lastAutoSpokenText)) {
                lastAutoSpokenText = spokenKey;
                ttsHelper.speak(res.getTranslatedText(), res.getTargetCode(), reason -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), reason, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });

        voiceViewModel.getCurrentFavorite().observe(getViewLifecycleOwner(), fav -> {
            boolean isFav = Boolean.TRUE.equals(fav);
            binding.btnVoiceFavorite.setIconResource(
                    isFav ? R.drawable.ic_favorite : R.drawable.ic_star_outline);
        });
    }

    private void setupListeners() {
        binding.btnVoiceBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnVoiceHistory.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.historyFragment));

        binding.btnVoiceSource.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(
                                true, sharedViewModel.getSourceLanguage().getCode(), false)
                        .show(getChildFragmentManager(), "voice_source_picker"));

        binding.btnVoiceTarget.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(
                                false, sharedViewModel.getTargetLanguage().getCode(), false)
                        .show(getChildFragmentManager(), "voice_target_picker"));

        binding.btnVoiceSwap.setOnClickListener(v -> {
            if (!sharedViewModel.swapLanguages()) {
                Toast.makeText(requireContext(),
                        R.string.voice_speech_auto_warning,
                        Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnVoiceGrantPermission.setOnClickListener(v ->
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO));

        binding.btnVoiceMic.setOnClickListener(v -> {
            if (speechHelper.isListening()) {
                speechHelper.stopListening();
            } else {
                requestMicAndListen();
            }
        });

        binding.btnVoiceStart.setOnClickListener(v -> requestMicAndListen());

        binding.btnVoiceStop.setOnClickListener(v -> {
            if (speechHelper != null) {
                speechHelper.stopListening();
            }
        });

        binding.btnVoiceRetry.setOnClickListener(v -> {
            if (ttsHelper != null) {
                ttsHelper.stop();
            }
            requestMicAndListen();
        });

        binding.switchVoiceAutoSpeak.setOnCheckedChangeListener((buttonView, isChecked) ->
                voiceViewModel.setAutoSpeak(isChecked));

        binding.btnVoiceTranslateManual.setOnClickListener(v -> {
            String text = binding.etVoiceTranscript.getText() != null
                    ? binding.etVoiceTranscript.getText().toString()
                    : "";
            voiceViewModel.translateSpokenText(
                    text,
                    sharedViewModel.getSourceLanguage().getCode(),
                    sharedViewModel.getTargetLanguage().getCode());
        });

        binding.btnVoiceListen.setOnClickListener(v -> {
            TranslationResult res = voiceViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ttsHelper.speak(res.getTranslatedText(), res.getTargetCode(), reason -> {
                if (isAdded()) {
                    Toast.makeText(requireContext(), reason, Toast.LENGTH_LONG).show();
                }
            });
        });

        binding.btnVoiceCopy.setOnClickListener(v -> {
            TranslationResult res = voiceViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ClipboardManager clipboard = (ClipboardManager)
                    requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(
                        ClipData.newPlainText("BRIDGE Voice Translation", res.getTranslatedText()));
                Toast.makeText(requireContext(), R.string.text_copied, Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnVoiceShare.setOnClickListener(v -> {
            TranslationResult res = voiceViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, res.getTranslatedText());
            startActivity(Intent.createChooser(shareIntent, getString(R.string.text_share)));
        });

        binding.btnVoiceFavorite.setOnClickListener(v -> {
            voiceViewModel.toggleFavorite();
            boolean isFav = Boolean.TRUE.equals(voiceViewModel.getCurrentFavorite().getValue());
            Toast.makeText(requireContext(),
                    isFav ? R.string.text_favorited : R.string.text_unfavorited,
                    Toast.LENGTH_SHORT).show();
        });

        binding.btnVoiceAiAssist.setOnClickListener(v -> {
            TranslationResult res = voiceViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            AiAssistBottomSheet.newTranslationInstance(
                    res.getSourceText(),
                    res.getTranslatedText(),
                    res.getResolvedSourceCode(),
                    res.getTargetCode()
            ).show(getChildFragmentManager(), "voice_ai_assist");
        });
    }

    private void requestMicAndListen() {
        String sourceCode = sharedViewModel.getSourceLanguage().getCode();
        if (LanguageRegistry.AUTO_CODE.equals(sourceCode)) {
            voiceViewModel.onSpeechError(getString(R.string.voice_speech_auto_warning));
            LanguagePickerBottomSheet.newInstance(true, LanguageRegistry.DEFAULT_SOURCE_CODE, false)
                    .show(getChildFragmentManager(), "voice_source_picker");
            return;
        }
        if (!speechHelper.isRecognitionAvailable()) {
            voiceViewModel.onSpeechError(getString(R.string.voice_speech_unavailable));
            return;
        }
        if (!SpeechLocaleMapper.isSpeechSupported(sourceCode)) {
            LanguageItem item = LanguageRegistry.getByCode(sourceCode);
            voiceViewModel.onSpeechError(
                    getString(R.string.voice_lang_unavailable_format, item.getEnglishName()));
            return;
        }

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            beginVoiceRecognition();
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void beginVoiceRecognition() {
        if (ttsHelper != null) {
            ttsHelper.stop();
        }
        String sourceCode = sharedViewModel.getSourceLanguage().getCode();
        String targetCode = sharedViewModel.getTargetLanguage().getCode();

        speechHelper.startListening(sourceCode, new SpeechRecognitionHelper.SpeechCallback() {
            @Override
            public void onReadyForSpeech() {
                if (!isAdded()) {
                    return;
                }
                voiceViewModel.onListeningStarted(getString(R.string.voice_listening_status));
            }

            @Override
            public void onRmsChanged(float rmsdB) {
                if (binding == null) {
                    return;
                }
                int level = Math.max(5, Math.min(100, (int) ((rmsdB + 2f) * 8f)));
                binding.progressVoiceLevel.setProgress(level);
            }

            @Override
            public void onPartialResult(String partialText) {
                if (isAdded()) {
                    voiceViewModel.onPartialTranscript(partialText);
                }
            }

            @Override
            public void onFinalResult(String recognizedText) {
                if (isAdded()) {
                    voiceViewModel.translateSpokenText(recognizedText, sourceCode, targetCode);
                }
            }

            @Override
            public void onError(int errorCode, String errorMessage) {
                if (isAdded()) {
                    voiceViewModel.onSpeechError(errorMessage);
                }
            }

            @Override
            public void onListeningStopped() {
                if (isAdded()) {
                    voiceViewModel.onListeningStopped();
                }
            }
        });
    }

    private void updateCapabilityAndPermissionBanner() {
        if (binding == null || sharedViewModel == null) {
            return;
        }
        boolean hasMicPerm = ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

        String srcCode = sharedViewModel.getSourceLanguage().getCode();
        String tgtCode = sharedViewModel.getTargetLanguage().getCode();
        LanguageItem tgtItem = LanguageRegistry.getByCode(tgtCode);

        StringBuilder notes = new StringBuilder();
        boolean showGrantBtn = false;

        if (!hasMicPerm) {
            notes.append(getString(R.string.voice_mic_permission_needed));
            showGrantBtn = true;
        } else if (LanguageRegistry.AUTO_CODE.equals(srcCode)) {
            notes.append(getString(R.string.voice_speech_auto_warning));
        } else if (!speechHelper.isRecognitionAvailable()) {
            notes.append(getString(R.string.voice_speech_unavailable));
        } else if (!SpeechLocaleMapper.isSpeechSupported(srcCode)) {
            notes.append("Speech input may be limited for ").append(LanguageRegistry.getByCode(srcCode).getEnglishName()).append(".");
        }

        if (!SpeechLocaleMapper.isTtsSupported(tgtCode)) {
            if (notes.length() > 0) {
                notes.append("\n");
            }
            notes.append(getString(R.string.voice_tts_unavailable_note, tgtItem.getEnglishName()));
        }

        if (notes.length() > 0) {
            binding.cardVoiceNotice.setVisibility(View.VISIBLE);
            binding.tvVoiceNotice.setText(notes.toString());
            binding.btnVoiceGrantPermission.setVisibility(showGrantBtn ? View.VISIBLE : View.GONE);
        } else {
            binding.cardVoiceNotice.setVisibility(View.GONE);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (speechHelper != null) {
            speechHelper.destroy();
            speechHelper = null;
        }
        if (ttsHelper != null) {
            ttsHelper.shutdown();
            ttsHelper = null;
        }
        binding = null;
    }
}
