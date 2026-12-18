package com.example.bridge.ui.conversation;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.R;
import com.example.bridge.data.local.ConversationEntity;
import com.example.bridge.data.local.ConversationMessageEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.speech.SpeechLocaleMapper;
import com.example.bridge.speech.SpeechRecognitionHelper;
import com.example.bridge.speech.TtsHelper;
import com.example.bridge.ui.ai.AiAssistBottomSheet;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentLiveConversationBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Dual-speaker Live Conversation Translator supporting real-time Speech-to-Text for
 * Speaker A and Speaker B, translated chat bubbles, TTS playback, manual correction,
 * and optional text-only Room session history without recording audio files.
 */
public class LiveConversationFragment extends Fragment implements ConversationAdapter.OnMessageActionListener {

    private FragmentLiveConversationBinding binding;
    private LiveConversationViewModel viewModel;
    private ConversationAdapter adapter;
    private SpeechRecognitionHelper speechHelper;
    private TtsHelper ttsHelper;

    private int pendingSpeakerRole = ConversationMessageEntity.SPEAKER_A;
    private boolean ignoreSwitchCallbacks = false;

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted)) {
                    startListeningForSpeaker(pendingSpeakerRole);
                } else {
                    showErrorBanner(getString(R.string.voice_mic_permission_needed));
                }
            });

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentLiveConversationBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(LiveConversationViewModel.class);
        speechHelper = new SpeechRecognitionHelper(requireContext());
        ttsHelper = new TtsHelper(requireContext());

        adapter = new ConversationAdapter(this);
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        layoutManager.setStackFromEnd(true);
        binding.rvConversationMessages.setLayoutManager(layoutManager);
        binding.rvConversationMessages.setAdapter(adapter);

        setupLanguagePickerListener();
        setupAiSuggestionListener();
        observeViewModel();
        setupListeners();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            boolean aiEnabled = new BridgePreferences(requireContext()).isAiAssistEnabled();
            binding.btnConvAiSuggest.setVisibility(aiEnabled ? View.VISIBLE : View.GONE);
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
                    boolean isSpeakerA = result.getBoolean(LanguagePickerBottomSheet.RESULT_IS_SOURCE);
                    if (code != null) {
                        if (isSpeakerA) {
                            viewModel.setSpeakerALang(code);
                        } else {
                            viewModel.setSpeakerBLang(code);
                        }
                    }
                }
        );
    }

    private void setupAiSuggestionListener() {
        getChildFragmentManager().setFragmentResultListener(
                AiAssistBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> {
                    String suggestion = result.getString(AiAssistBottomSheet.RESULT_SUGGESTION_TEXT);
                    if (suggestion != null && !suggestion.trim().isEmpty()) {
                        submitAndSpeakTurn(ConversationMessageEntity.SPEAKER_A, suggestion.trim());
                    }
                }
        );
    }

    private void observeViewModel() {
        viewModel.getSpeakerALang().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvConvSpeakerALang.setText(item.getEnglishName());
            binding.btnConvSpeakA.setText(getString(R.string.conv_speak_format, item.getEnglishName()));
        });

        viewModel.getSpeakerBLang().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvConvSpeakerBLang.setText(item.getEnglishName());
            binding.btnConvSpeakB.setText(getString(R.string.conv_speak_format, item.getEnglishName()));
        });

        viewModel.getSaveHistoryEnabled().observe(getViewLifecycleOwner(), enabled -> {
            ignoreSwitchCallbacks = true;
            binding.switchConvSaveHistory.setChecked(Boolean.TRUE.equals(enabled));
            ignoreSwitchCallbacks = false;
        });

        viewModel.getMessages().observe(getViewLifecycleOwner(), list -> {
            adapter.submitList(list);
            boolean isEmpty = list == null || list.isEmpty();
            binding.layoutConvEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            if (!isEmpty) {
                binding.rvConversationMessages.scrollToPosition(list.size() - 1);
            }
        });

        viewModel.getStatusMessage().observe(getViewLifecycleOwner(), status -> {
            if (status != null && !status.isEmpty()) {
                binding.cardConvLiveStatus.setVisibility(View.VISIBLE);
                binding.tvConvLiveStatusTitle.setText(status);
                binding.tvConvLivePartial.setText("");
                binding.btnConvStopListening.setVisibility(View.GONE);
                binding.btnConvRetryListening.setVisibility(View.GONE);
            } else if (!speechHelper.isListening() && viewModel.getErrorMessage().getValue() == null) {
                binding.cardConvLiveStatus.setVisibility(View.GONE);
            }
        });

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err != null && !err.isEmpty()) {
                showErrorBanner(err);
            }
        });
    }

    private void setupListeners() {
        binding.btnConvBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnConvSpeakerALang.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, viewModel.getSpeakerACode(), false)
                        .show(getChildFragmentManager(), "conv_speaker_a_picker"));

        binding.btnConvSpeakerBLang.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, viewModel.getSpeakerBCode(), false)
                        .show(getChildFragmentManager(), "conv_speaker_b_picker"));

        binding.btnConvSwap.setOnClickListener(v -> viewModel.swapSpeakerLanguages());

        binding.switchConvSaveHistory.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!ignoreSwitchCallbacks) {
                viewModel.setSaveHistoryEnabled(isChecked);
            }
        });

        binding.btnConvSpeakA.setOnClickListener(v -> requestMicAndListen(ConversationMessageEntity.SPEAKER_A));
        binding.btnConvSpeakB.setOnClickListener(v -> requestMicAndListen(ConversationMessageEntity.SPEAKER_B));

        binding.btnConvTypeA.setOnClickListener(v -> showManualInputDialog(ConversationMessageEntity.SPEAKER_A));
        binding.btnConvTypeB.setOnClickListener(v -> showManualInputDialog(ConversationMessageEntity.SPEAKER_B));

        binding.btnConvStopListening.setOnClickListener(v -> {
            if (speechHelper != null) {
                speechHelper.stopListening();
            }
        });

        binding.btnConvRetryListening.setOnClickListener(v ->
                requestMicAndListen(pendingSpeakerRole));

        binding.btnConvClear.setOnClickListener(v -> {
            List<ConversationUiMessage> current = viewModel.getMessages().getValue();
            if (current == null || current.isEmpty()) {
                return;
            }
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.conv_clear_confirm_title)
                    .setMessage(R.string.conv_clear_confirm_msg)
                    .setPositiveButton(R.string.conv_clear_btn, (dialog, which) ->
                            viewModel.clearCurrentConversation())
                    .setNegativeButton(R.string.history_cancel_btn, null)
                    .show();
        });

        binding.btnConvSaved.setOnClickListener(v -> openSavedSessionsDialog());

        binding.btnConvAiSuggest.setOnClickListener(v -> {
            List<ConversationUiMessage> current = viewModel.getMessages().getValue();
            String latestText = "";
            if (current != null && !current.isEmpty()) {
                latestText = current.get(current.size() - 1).getOriginalText();
            }
            AiAssistBottomSheet.newConversationInstance(
                    latestText,
                    viewModel.getSpeakerACode(),
                    viewModel.getSpeakerBCode()
            ).show(getChildFragmentManager(), "conv_ai_assist");
        });
    }

    private void requestMicAndListen(int speakerRole) {
        pendingSpeakerRole = speakerRole;
        String langCode = speakerRole == ConversationMessageEntity.SPEAKER_A
                ? viewModel.getSpeakerACode()
                : viewModel.getSpeakerBCode();

        if (!speechHelper.isRecognitionAvailable()) {
            showErrorBanner(getString(R.string.voice_speech_unavailable));
            return;
        }
        if (!SpeechLocaleMapper.isSpeechSupported(langCode)) {
            LanguageItem item = LanguageRegistry.getByCode(langCode);
            showErrorBanner(getString(R.string.conv_lang_unavailable_format, item.getEnglishName()));
            return;
        }

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startListeningForSpeaker(speakerRole);
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void startListeningForSpeaker(int speakerRole) {
        if (ttsHelper != null) {
            ttsHelper.stop();
        }
        String langCode = speakerRole == ConversationMessageEntity.SPEAKER_A
                ? viewModel.getSpeakerACode()
                : viewModel.getSpeakerBCode();
        LanguageItem item = LanguageRegistry.getByCode(langCode);
        String speakerLabel = getString(speakerRole == ConversationMessageEntity.SPEAKER_A
                ? R.string.conv_speaker_a
                : R.string.conv_speaker_b);

        speechHelper.startListening(langCode, new SpeechRecognitionHelper.SpeechCallback() {
            @Override
            public void onReadyForSpeech() {
                if (binding == null) {
                    return;
                }
                binding.cardConvLiveStatus.setVisibility(View.VISIBLE);
                binding.cardConvLiveStatus.setStrokeColor(ContextCompat.getColor(
                        requireContext(),
                        speakerRole == ConversationMessageEntity.SPEAKER_A
                                ? R.color.bridge_cyan
                                : R.color.bridge_violet));
                binding.tvConvLiveStatusTitle.setText(getString(
                        R.string.conv_listening_format, speakerLabel, item.getEnglishName()));
                binding.tvConvLivePartial.setText("…");
                binding.btnConvStopListening.setVisibility(View.VISIBLE);
                binding.btnConvRetryListening.setVisibility(View.GONE);
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onPartialResult(String partialText) {
                if (binding != null) {
                    binding.tvConvLivePartial.setText(partialText);
                }
            }

            @Override
            public void onFinalResult(String recognizedText) {
                if (!isAdded()) {
                    return;
                }
                if (binding != null) {
                    binding.btnConvStopListening.setVisibility(View.GONE);
                    binding.tvConvLivePartial.setText(recognizedText);
                }
                submitAndSpeakTurn(speakerRole, recognizedText);
            }

            @Override
            public void onError(int errorCode, String errorMessage) {
                if (isAdded()) {
                    showErrorBanner(errorMessage);
                }
            }

            @Override
            public void onListeningStopped() {
                if (binding != null) {
                    binding.btnConvStopListening.setVisibility(View.GONE);
                }
            }
        });
    }

    private void submitAndSpeakTurn(int speakerRole, String text) {
        viewModel.submitSpeakerUtterance(speakerRole, text, message -> {
            if (!isAdded() || ttsHelper == null) {
                return;
            }
            if (SpeechLocaleMapper.isTtsSupported(message.getTargetLanguage())) {
                ttsHelper.speak(message.getTranslatedText(), message.getTargetLanguage(), reason -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), reason, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void showErrorBanner(String message) {
        if (binding == null) {
            return;
        }
        binding.cardConvLiveStatus.setVisibility(View.VISIBLE);
        binding.cardConvLiveStatus.setStrokeColor(
                ContextCompat.getColor(requireContext(), R.color.bridge_error));
        binding.tvConvLiveStatusTitle.setText(message);
        binding.tvConvLivePartial.setText("");
        binding.btnConvStopListening.setVisibility(View.GONE);
        binding.btnConvRetryListening.setVisibility(View.VISIBLE);
    }

    private void showManualInputDialog(int speakerRole) {
        String langCode = speakerRole == ConversationMessageEntity.SPEAKER_A
                ? viewModel.getSpeakerACode()
                : viewModel.getSpeakerBCode();
        LanguageItem lang = LanguageRegistry.getByCode(langCode);
        String speakerName = getString(speakerRole == ConversationMessageEntity.SPEAKER_A
                ? R.string.conv_speaker_a
                : R.string.conv_speaker_b);

        EditText input = createDialogEditText("", getString(R.string.conv_edit_hint));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.conv_type_message_title, speakerName + " (" + lang.getEnglishName() + ")"))
                .setView(wrapDialogPadding(input))
                .setPositiveButton(R.string.text_translate_button, (dialog, which) -> {
                    String entered = input.getText().toString().trim();
                    if (!entered.isEmpty()) {
                        submitAndSpeakTurn(speakerRole, entered);
                    }
                })
                .setNegativeButton(R.string.history_cancel_btn, null)
                .show();
    }

    @Override
    public void onPlayTranslation(ConversationUiMessage message) {
        if (ttsHelper == null || message == null) {
            return;
        }
        ttsHelper.speak(message.getTranslatedText(), message.getTargetLanguage(), reason -> {
            if (isAdded()) {
                Toast.makeText(requireContext(), reason, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onEditMessage(ConversationUiMessage message) {
        if (message == null) {
            return;
        }
        EditText input = createDialogEditText(
                message.getOriginalText(), getString(R.string.conv_edit_hint));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.conv_edit_title)
                .setView(wrapDialogPadding(input))
                .setPositiveButton(R.string.conv_edit_save, (dialog, which) -> {
                    String corrected = input.getText().toString().trim();
                    if (!corrected.isEmpty()) {
                        viewModel.editAndRetranslateMessage(message, corrected);
                    }
                })
                .setNegativeButton(R.string.history_cancel_btn, null)
                .show();
    }

    private void openSavedSessionsDialog() {
        viewModel.getSavedConversations().observe(getViewLifecycleOwner(), new androidx.lifecycle.Observer<>() {
            @Override
            public void onChanged(List<ConversationEntity> sessions) {
                viewModel.getSavedConversations().removeObserver(this);
                if (!isAdded()) {
                    return;
                }
                if (sessions == null || sessions.isEmpty()) {
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.conv_saved_sessions_title)
                            .setMessage(R.string.conv_saved_empty)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                    return;
                }
                String[] titles = new String[sessions.size()];
                for (int i = 0; i < sessions.size(); i++) {
                    ConversationEntity entity = sessions.get(i);
                    titles[i] = entity.getTitle() != null
                            ? entity.getTitle()
                            : (entity.getSpeakerALang() + " ↔ " + entity.getSpeakerBLang());
                }
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.conv_saved_sessions_title)
                        .setItems(titles, (dialog, index) -> {
                            ConversationEntity selected = sessions.get(index);
                            new MaterialAlertDialogBuilder(requireContext())
                                    .setTitle(titles[index])
                                    .setPositiveButton(R.string.conv_open_session, (d, w) ->
                                            viewModel.loadSavedConversation(selected))
                                    .setNeutralButton(R.string.conv_delete_session_btn, (d, w) ->
                                            viewModel.deleteSavedConversation(selected.getId()))
                                    .setNegativeButton(R.string.history_cancel_btn, null)
                                    .show();
                        })
                        .setNegativeButton(R.string.history_cancel_btn, null)
                        .show();
            }
        });
    }

    private EditText createDialogEditText(String initialText, String hint) {
        EditText editText = new EditText(requireContext());
        editText.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setHint(hint);
        editText.setText(initialText);
        if (initialText != null) {
            editText.setSelection(initialText.length());
        }
        return editText;
    }

    private View wrapDialogPadding(EditText editText) {
        LinearLayout container = new LinearLayout(requireContext());
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(editText, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return container;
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
