package com.example.bridge.ui.translate;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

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
import com.example.bridge.data.repository.ModelManagerRepository;
import com.example.bridge.speech.TtsHelper;
import com.example.bridge.translator.MlKitTranslationEngine;
import com.example.bridge.translator.TranslationResult;
import com.example.bridge.ui.ai.AiAssistBottomSheet;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentTextTranslatorBinding;

/**
 * Full Text Translator screen powered by ML Kit Language ID, ML Kit Translation,
 * Android TextToSpeech, and Room history/favorites persistence.
 */
public class TextTranslatorFragment extends Fragment {

    private FragmentTextTranslatorBinding binding;
    private BridgeViewModel sharedViewModel;
    private TextTranslatorViewModel translatorViewModel;
    private ModelManagerRepository modelManagerRepository;
    private TtsHelper ttsHelper;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentTextTranslatorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sharedViewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);
        translatorViewModel = new ViewModelProvider(this).get(TextTranslatorViewModel.class);
        modelManagerRepository = new ModelManagerRepository(requireContext());
        ttsHelper = new TtsHelper(requireContext());

        setupLanguagePickerListener();
        observeViewModels();
        setupListeners();
        updateCharacterCounter(0);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshPairOfflineBadge();
        if (binding != null) {
            boolean aiEnabled = new BridgePreferences(requireContext()).isAiAssistEnabled();
            binding.btnResultAiAssist.setVisibility(aiEnabled ? View.VISIBLE : View.GONE);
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
            binding.tvTranslateSourceName.setText(item.getEnglishName());
            refreshPairOfflineBadge();
        });

        sharedViewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvTranslateTargetName.setText(item.getEnglishName());
            refreshPairOfflineBadge();
        });

        translatorViewModel.getLoading().observe(getViewLifecycleOwner(), isLoading -> {
            boolean loading = Boolean.TRUE.equals(isLoading);
            binding.layoutTranslateLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
            binding.btnRunTranslate.setEnabled(!loading);
        });

        translatorViewModel.getStatusMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null) {
                binding.tvTranslateStatus.setText(msg);
            }
        });

        translatorViewModel.getError().observe(getViewLifecycleOwner(), err -> {
            if (err == null) {
                binding.cardTranslateError.setVisibility(View.GONE);
            } else {
                binding.cardTranslateError.setVisibility(View.VISIBLE);
                binding.tvTranslateError.setText(err.getMessage());
                binding.cardTranslateResult.setVisibility(View.GONE);
            }
        });

        translatorViewModel.getResult().observe(getViewLifecycleOwner(), res -> {
            if (res == null) {
                binding.cardTranslateResult.setVisibility(View.GONE);
                binding.tvDetectedLanguageBadge.setVisibility(View.GONE);
                return;
            }
            binding.cardTranslateResult.setVisibility(View.VISIBLE);
            binding.tvTranslatedResult.setText(res.getTranslatedText());
            binding.tvEngineUsed.setText(getString(R.string.text_engine_format, res.getEngineUsed()));

            if (res.isAutoDetected()) {
                LanguageItem detected = LanguageRegistry.getByCode(res.getResolvedSourceCode());
                binding.tvDetectedLanguageBadge.setVisibility(View.VISIBLE);
                binding.tvDetectedLanguageBadge.setText(getString(
                        R.string.text_detected_format,
                        detected.getEnglishName(),
                        detected.getNativeName()));
            } else {
                binding.tvDetectedLanguageBadge.setVisibility(View.GONE);
            }
        });

        translatorViewModel.getCurrentFavorite().observe(getViewLifecycleOwner(), fav -> {
            boolean isFav = Boolean.TRUE.equals(fav);
            binding.btnResultFavorite.setIconResource(
                    isFav ? R.drawable.ic_favorite : R.drawable.ic_star_outline);
        });
    }

    private void setupListeners() {
        binding.btnTranslateBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnTranslateHistory.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.historyFragment));

        binding.btnTranslateSource.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, sharedViewModel.getSourceLanguage().getCode())
                        .show(getChildFragmentManager(), "translate_source_picker"));

        binding.btnTranslateTarget.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, sharedViewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "translate_target_picker"));

        binding.btnTranslateSwap.setOnClickListener(v -> {
            if (!sharedViewModel.swapLanguages()) {
                Toast.makeText(requireContext(),
                        R.string.swap_auto_warning,
                        Toast.LENGTH_SHORT).show();
            }
        });

        binding.etSourceText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                int len = s != null ? s.length() : 0;
                updateCharacterCounter(len);
                binding.btnClearInput.setVisibility(len > 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.btnClearInput.setOnClickListener(v -> {
            binding.etSourceText.setText("");
            translatorViewModel.clearOutput();
            if (ttsHelper != null) {
                ttsHelper.stop();
            }
        });

        binding.btnRunTranslate.setOnClickListener(v -> {
            String input = binding.etSourceText.getText() != null
                    ? binding.etSourceText.getText().toString()
                    : "";
            translatorViewModel.translate(
                    input,
                    sharedViewModel.getSourceLanguage().getCode(),
                    sharedViewModel.getTargetLanguage().getCode());
        });

        binding.btnResultCopy.setOnClickListener(v -> {
            TranslationResult res = translatorViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ClipboardManager clipboard = (ClipboardManager)
                    requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(
                        ClipData.newPlainText("BRIDGE Translation", res.getTranslatedText()));
                Toast.makeText(requireContext(), R.string.text_copied, Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnResultShare.setOnClickListener(v -> {
            TranslationResult res = translatorViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, res.getTranslatedText());
            startActivity(Intent.createChooser(shareIntent, getString(R.string.text_share)));
        });

        binding.btnResultListen.setOnClickListener(v -> {
            TranslationResult res = translatorViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            ttsHelper.speak(res.getTranslatedText(), res.getTargetCode(), reason -> {
                if (isAdded()) {
                    Toast.makeText(requireContext(), reason, Toast.LENGTH_LONG).show();
                }
            });
        });

        binding.btnResultFavorite.setOnClickListener(v -> {
            translatorViewModel.toggleFavorite();
            boolean isFav = Boolean.TRUE.equals(translatorViewModel.getCurrentFavorite().getValue());
            Toast.makeText(requireContext(),
                    isFav ? R.string.text_favorited : R.string.text_unfavorited,
                    Toast.LENGTH_SHORT).show();
        });

        binding.btnResultAiAssist.setOnClickListener(v -> {
            TranslationResult res = translatorViewModel.getResult().getValue();
            if (res == null) {
                return;
            }
            AiAssistBottomSheet.newTranslationInstance(
                    res.getSourceText(),
                    res.getTranslatedText(),
                    res.getResolvedSourceCode(),
                    res.getTargetCode()
            ).show(getChildFragmentManager(), "text_ai_assist");
        });

        binding.tvTranslateOfflineBadge.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.languagePacksFragment));
    }

    private void refreshPairOfflineBadge() {
        if (binding == null || sharedViewModel == null || modelManagerRepository == null) {
            return;
        }
        String src = sharedViewModel.getSourceLanguage().getCode();
        String tgt = sharedViewModel.getTargetLanguage().getCode();
        modelManagerRepository.checkPairOfflineReady(src, tgt, (offlineReady, supportedPair, detailLabel) -> {
            if (binding == null || !isAdded()) {
                return;
            }
            binding.tvTranslateOfflineBadge.setText(
                    getString(R.string.pair_offline_tap_to_manage, detailLabel));
            int colorRes = offlineReady
                    ? R.color.bridge_success
                    : (supportedPair ? R.color.bridge_warning : R.color.bridge_error);
            binding.tvTranslateOfflineBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), colorRes));
        });
    }

    private void updateCharacterCounter(int length) {
        binding.tvCharCounter.setText(getString(
                R.string.text_char_count_format,
                length,
                MlKitTranslationEngine.MAX_INPUT_CHARACTERS));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (ttsHelper != null) {
            ttsHelper.shutdown();
            ttsHelper = null;
        }
        binding = null;
    }
}
