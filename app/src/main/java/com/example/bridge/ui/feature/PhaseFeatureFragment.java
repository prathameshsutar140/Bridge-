package com.example.bridge.ui.feature;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentPhaseFeatureBinding;

/**
 * Clean Phase 1 destination screen for upcoming translation modules (Text, Conversation,
 * Voice, Camera, History, Favorites, and Language Packs) so every dashboard card navigates
 * to a real, informative screen with working language pair controls.
 */
public class PhaseFeatureFragment extends Fragment {

    private FragmentPhaseFeatureBinding binding;
    private BridgeViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentPhaseFeatureBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);

        String featureKey = getArguments() != null
                ? getArguments().getString("featureKey", "text")
                : "text";

        bindFeatureMetadata(featureKey);

        getChildFragmentManager().setFragmentResultListener(
                LanguagePickerBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> {
                    String code = result.getString(LanguagePickerBottomSheet.RESULT_CODE);
                    if (code != null) {
                        viewModel.setTargetLanguage(code);
                    }
                }
        );

        viewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> updatePairDisplay());
        viewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> updatePairDisplay());

        binding.btnFeatureBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnFeatureBackHome.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.homeFragment));

        binding.btnFeatureChangePair.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, viewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "feature_target_picker"));
    }

    private void updatePairDisplay() {
        LanguageItem source = LanguageRegistry.getByCode(viewModel.getSourceLanguage().getCode());
        LanguageItem target = LanguageRegistry.getByCode(viewModel.getTargetLanguage().getCode());

        binding.tvFeatureActivePair.setText(getString(
                R.string.feature_active_pair_format,
                source.getEnglishName() + " (" + source.getNativeName() + ")",
                target.getEnglishName() + " (" + target.getNativeName() + ")"));

        String capSummary = target.getEnglishName() + " capabilities: "
                + (target.isSupportsSpeechRecognition() ? "Speech ✓" : "Speech Limited")
                + " • "
                + (target.isSupportsTts() ? "TTS ✓" : "TTS Limited")
                + " • "
                + (target.isSupportsOnDeviceOcr() ? "On-device OCR ✓" : "Cloud OCR");
        binding.tvFeatureCapabilityNote.setText(capSummary);
    }

    private void bindFeatureMetadata(String key) {
        @StringRes int titleRes;
        @StringRes int badgeRes;
        @StringRes int summaryRes;
        @DrawableRes int iconRes;

        switch (key) {
            case "conversation":
                titleRes = R.string.mode_conversation_title;
                badgeRes = R.string.feature_phase_badge_4;
                summaryRes = R.string.feature_conversation_summary;
                iconRes = R.drawable.ic_conversation;
                break;
            case "voice":
                titleRes = R.string.mode_voice_title;
                badgeRes = R.string.feature_phase_badge_4;
                summaryRes = R.string.feature_voice_summary;
                iconRes = R.drawable.ic_mic;
                break;
            case "camera":
                titleRes = R.string.mode_camera_title;
                badgeRes = R.string.feature_phase_badge_5;
                summaryRes = R.string.feature_camera_summary;
                iconRes = R.drawable.ic_camera;
                break;
            case "history":
                titleRes = R.string.tool_history_title;
                badgeRes = R.string.feature_phase_badge_2;
                summaryRes = R.string.feature_history_summary;
                iconRes = R.drawable.ic_history;
                break;
            case "favorites":
                titleRes = R.string.tool_favorites_title;
                badgeRes = R.string.feature_phase_badge_2;
                summaryRes = R.string.feature_favorites_summary;
                iconRes = R.drawable.ic_favorite;
                break;
            case "packs":
                titleRes = R.string.tool_offline_title;
                badgeRes = R.string.feature_phase_badge_3;
                summaryRes = R.string.feature_packs_summary;
                iconRes = R.drawable.ic_offline_pack;
                break;
            case "text":
            default:
                titleRes = R.string.mode_text_title;
                badgeRes = R.string.feature_phase_badge_2;
                summaryRes = R.string.feature_text_summary;
                iconRes = R.drawable.ic_translate;
                break;
        }

        binding.tvFeatureHeaderTitle.setText(titleRes);
        binding.tvFeaturePhaseBadge.setText(badgeRes);
        binding.tvFeatureSummary.setText(summaryRes);
        binding.ivFeatureIcon.setImageResource(iconRes);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
