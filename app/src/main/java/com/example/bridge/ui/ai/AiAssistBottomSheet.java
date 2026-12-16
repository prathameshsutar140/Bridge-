package com.example.bridge.ui.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.example.R;
import com.example.bridge.ai.AiAssistResult;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.databinding.BottomSheetAiAssistBinding;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;

/**
 * Reusable BottomSheet displaying optional AI Assist insights (natural phrasing,
 * formal/informal registers, idioms, cultural context, and reply suggestions).
 */
public class AiAssistBottomSheet extends BottomSheetDialogFragment {

    public static final String REQUEST_KEY = "ai_suggestion_selected";
    public static final String RESULT_SUGGESTION_TEXT = "suggestion_text";

    private static final String ARG_MODE = "arg_mode";
    private static final String MODE_TRANSLATION = "mode_translation";
    private static final String MODE_CONVERSATION = "mode_conversation";

    private static final String ARG_PRIMARY_TEXT = "arg_primary_text";
    private static final String ARG_SECONDARY_TEXT = "arg_secondary_text";
    private static final String ARG_SOURCE_CODE = "arg_source_code";
    private static final String ARG_TARGET_CODE = "arg_target_code";

    private BottomSheetAiAssistBinding binding;
    private AiAssistViewModel viewModel;
    private String mode = MODE_TRANSLATION;

    public static AiAssistBottomSheet newTranslationInstance(
            String sourceText,
            String translatedText,
            String sourceCode,
            String targetCode) {
        AiAssistBottomSheet sheet = new AiAssistBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_MODE, MODE_TRANSLATION);
        args.putString(ARG_PRIMARY_TEXT, sourceText);
        args.putString(ARG_SECONDARY_TEXT, translatedText);
        args.putString(ARG_SOURCE_CODE, sourceCode);
        args.putString(ARG_TARGET_CODE, targetCode);
        sheet.setArguments(args);
        return sheet;
    }

    public static AiAssistBottomSheet newConversationInstance(
            String latestMessageText,
            String speakerACode,
            String speakerBCode) {
        AiAssistBottomSheet sheet = new AiAssistBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_MODE, MODE_CONVERSATION);
        args.putString(ARG_PRIMARY_TEXT, latestMessageText);
        args.putString(ARG_SECONDARY_TEXT, "");
        args.putString(ARG_SOURCE_CODE, speakerACode);
        args.putString(ARG_TARGET_CODE, speakerBCode);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = BottomSheetAiAssistBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(AiAssistViewModel.class);

        Bundle args = getArguments();
        mode = args != null ? args.getString(ARG_MODE, MODE_TRANSLATION) : MODE_TRANSLATION;
        String primaryText = args != null ? args.getString(ARG_PRIMARY_TEXT, "") : "";
        String secondaryText = args != null ? args.getString(ARG_SECONDARY_TEXT, "") : "";
        String srcCode = args != null
                ? args.getString(ARG_SOURCE_CODE, LanguageRegistry.DEFAULT_SOURCE_CODE)
                : LanguageRegistry.DEFAULT_SOURCE_CODE;
        String tgtCode = args != null
                ? args.getString(ARG_TARGET_CODE, LanguageRegistry.DEFAULT_TARGET_CODE)
                : LanguageRegistry.DEFAULT_TARGET_CODE;

        LanguageItem srcLang = LanguageRegistry.getByCode(srcCode);
        LanguageItem tgtLang = LanguageRegistry.getByCode(tgtCode);
        binding.tvAiPhrasePair.setText(getString(
                R.string.feature_active_pair_format,
                srcLang.getEnglishName(),
                tgtLang.getEnglishName()));

        if (MODE_CONVERSATION.equals(mode)) {
            binding.tvAiPhrasePrimary.setText(
                    primaryText.trim().isEmpty()
                            ? getString(R.string.conv_empty_title)
                            : primaryText.trim());
            binding.tvAiPhraseSecondary.setVisibility(View.GONE);
        } else {
            binding.tvAiPhrasePrimary.setText(primaryText);
            if (!secondaryText.trim().isEmpty()) {
                binding.tvAiPhraseSecondary.setVisibility(View.VISIBLE);
                binding.tvAiPhraseSecondary.setText(secondaryText);
            } else {
                binding.tvAiPhraseSecondary.setVisibility(View.GONE);
            }
        }

        binding.btnAiClose.setOnClickListener(v -> dismiss());

        observeViewModel();

        if (savedInstanceState == null) {
            if (MODE_CONVERSATION.equals(mode)) {
                viewModel.loadConversationSuggestions(primaryText, srcCode, tgtCode);
            } else {
                viewModel.loadTranslationInsights(primaryText, secondaryText, srcCode, tgtCode);
            }
        }
    }

    private void observeViewModel() {
        viewModel.getLoading().observe(getViewLifecycleOwner(), isLoading ->
                binding.layoutAiLoading.setVisibility(
                        Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE));

        viewModel.getErrorMessage().observe(getViewLifecycleOwner(), err -> {
            if (err == null || err.isEmpty()) {
                binding.cardAiError.setVisibility(View.GONE);
            } else {
                binding.cardAiError.setVisibility(View.VISIBLE);
                binding.tvAiError.setText(err);
                binding.layoutAiResultContainer.setVisibility(View.GONE);
            }
        });

        viewModel.getResult().observe(getViewLifecycleOwner(), res -> {
            if (res == null) {
                binding.layoutAiResultContainer.setVisibility(View.GONE);
                return;
            }
            binding.layoutAiResultContainer.setVisibility(View.VISIBLE);
            binding.cardAiFirebaseNotice.setVisibility(
                    res.isSamplePreview() ? View.VISIBLE : View.GONE);

            binding.tvAiNatural.setText(res.getNaturalTranslation());
            binding.tvAiFormal.setText(getString(R.string.ai_formal_prefix, res.getFormalAlternative()));
            binding.tvAiInformal.setText(getString(R.string.ai_informal_prefix, res.getInformalAlternative()));
            binding.tvAiIdioms.setText(res.getIdiomExplanation());
            binding.tvAiCulture.setText(res.getCulturalContext());

            renderSuggestions(res);
        });
    }

    private void renderSuggestions(AiAssistResult res) {
        binding.layoutAiSuggestionsContainer.removeAllViews();
        int marginBottom = Math.round(8 * getResources().getDisplayMetrics().density);
        for (String suggestion : res.getConversationSuggestions()) {
            MaterialButton pill = new MaterialButton(
                    requireContext(),
                    null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = marginBottom;
            pill.setLayoutParams(params);
            pill.setMinimumHeight(Math.round(48 * getResources().getDisplayMetrics().density));
            pill.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            pill.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            pill.setAllCaps(false);
            pill.setText(suggestion);
            pill.setOnClickListener(v -> handleSuggestionTap(suggestion));
            binding.layoutAiSuggestionsContainer.addView(pill);
        }
    }

    private void handleSuggestionTap(String suggestion) {
        if (MODE_CONVERSATION.equals(mode)) {
            Bundle result = new Bundle();
            result.putString(RESULT_SUGGESTION_TEXT, suggestion);
            getParentFragmentManager().setFragmentResult(REQUEST_KEY, result);
            dismiss();
        } else {
            ClipboardManager clipboard = (ClipboardManager)
                    requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("BRIDGE AI Suggestion", suggestion));
                Toast.makeText(requireContext(), R.string.ai_suggestion_copied, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
