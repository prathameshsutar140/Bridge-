package com.example.bridge.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.ui.cloud.CloudSyncViewModel;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentSettingsBinding;

/**
 * Settings screen controlling Cloud Sync & Google Sign-In, Dark/Light/System theme,
 * default languages, accessibility reading font size, privacy information, and onboarding replay.
 */
public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;
    private BridgeViewModel viewModel;
    private CloudSyncViewModel cloudSyncViewModel;
    private boolean ignoreToggleEvents = false;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);
        cloudSyncViewModel = new ViewModelProvider(requireActivity()).get(CloudSyncViewModel.class);

        setupLanguageResultListener();
        observeSettings();
        setupListeners();
    }

    private void setupLanguageResultListener() {
        getChildFragmentManager().setFragmentResultListener(
                LanguagePickerBottomSheet.REQUEST_KEY,
                getViewLifecycleOwner(),
                (requestKey, result) -> {
                    String code = result.getString(LanguagePickerBottomSheet.RESULT_CODE);
                    boolean isSource = result.getBoolean(LanguagePickerBottomSheet.RESULT_IS_SOURCE);
                    if (code != null) {
                        if (isSource) {
                            viewModel.setSourceLanguage(code);
                        } else {
                            viewModel.setTargetLanguage(code);
                        }
                    }
                }
        );
    }

    private void observeSettings() {
        cloudSyncViewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) {
                return;
            }
            if (state.signedIn) {
                binding.tvSettingsCloudTitle.setText(state.displayName);
                String desc = (state.email != null && !state.email.isEmpty())
                        ? state.email + " • " + getString(R.string.cloud_last_sync_format, state.lastSyncLabel)
                        : getString(R.string.settings_cloud_manage_desc);
                binding.tvSettingsCloudDesc.setText(desc);
            } else {
                binding.tvSettingsCloudTitle.setText(R.string.settings_cloud_signed_out_title);
                binding.tvSettingsCloudDesc.setText(R.string.settings_cloud_signed_out_desc);
            }
        });

        viewModel.getThemeMode().observe(getViewLifecycleOwner(), mode -> {
            ignoreToggleEvents = true;
            if (mode == BridgePreferences.THEME_DARK) {
                binding.toggleGroupTheme.check(R.id.btnThemeDark);
            } else if (mode == BridgePreferences.THEME_LIGHT) {
                binding.toggleGroupTheme.check(R.id.btnThemeLight);
            } else {
                binding.toggleGroupTheme.check(R.id.btnThemeSystem);
            }
            ignoreToggleEvents = false;
        });

        viewModel.getFontScale().observe(getViewLifecycleOwner(), scale -> {
            ignoreToggleEvents = true;
            if (scale >= 1.25f) {
                binding.toggleGroupFontScale.check(R.id.btnFontExtraLarge);
            } else if (scale >= 1.10f) {
                binding.toggleGroupFontScale.check(R.id.btnFontLarge);
            } else {
                binding.toggleGroupFontScale.check(R.id.btnFontStandard);
            }
            ignoreToggleEvents = false;
        });

        viewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvSettingsSourceValue.setText(
                    item.getEnglishName() + " (" + item.getNativeName() + ")");
        });

        viewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvSettingsTargetValue.setText(
                    item.getEnglishName() + " (" + item.getNativeName() + ")");
        });

        BridgePreferences prefs = new BridgePreferences(requireContext());
        binding.switchSaveHistory.setChecked(prefs.isSaveHistoryEnabled());
        binding.switchSaveConversationHistory.setChecked(prefs.isSaveConversationHistory());
        binding.switchAiAssistEnabled.setChecked(prefs.isAiAssistEnabled());
    }

    private void setupListeners() {
        binding.rowSettingsCloudSync.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigate(R.id.cloudSyncFragment));

        binding.toggleGroupTheme.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || ignoreToggleEvents) {
                return;
            }
            if (checkedId == R.id.btnThemeDark) {
                viewModel.setThemeMode(BridgePreferences.THEME_DARK);
            } else if (checkedId == R.id.btnThemeLight) {
                viewModel.setThemeMode(BridgePreferences.THEME_LIGHT);
            } else {
                viewModel.setThemeMode(BridgePreferences.THEME_SYSTEM);
            }
        });

        binding.toggleGroupFontScale.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked || ignoreToggleEvents) {
                return;
            }
            float newScale = BridgePreferences.FONT_SCALE_STANDARD;
            if (checkedId == R.id.btnFontLarge) {
                newScale = BridgePreferences.FONT_SCALE_LARGE;
            } else if (checkedId == R.id.btnFontExtraLarge) {
                newScale = BridgePreferences.FONT_SCALE_EXTRA_LARGE;
            }
            Float currentScale = viewModel.getFontScale().getValue();
            if (currentScale == null || Math.abs(currentScale - newScale) > 0.01f) {
                viewModel.setFontScale(newScale);
                requireActivity().recreate();
            }
        });

        binding.rowSettingsSource.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, viewModel.getSourceLanguage().getCode())
                        .show(getChildFragmentManager(), "settings_source_picker"));

        binding.rowSettingsTarget.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, viewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "settings_target_picker"));

        binding.rowSettingsPrivacy.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString("infoType", "privacy");
            Navigation.findNavController(requireView()).navigate(R.id.infoFragment, args);
        });

        binding.rowSettingsAbout.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString("infoType", "about");
            Navigation.findNavController(requireView()).navigate(R.id.infoFragment, args);
        });

        binding.switchSaveHistory.setOnCheckedChangeListener((buttonView, isChecked) ->
                new BridgePreferences(requireContext()).setSaveHistoryEnabled(isChecked));

        binding.switchSaveConversationHistory.setOnCheckedChangeListener((buttonView, isChecked) ->
                new BridgePreferences(requireContext()).setSaveConversationHistory(isChecked));

        binding.switchAiAssistEnabled.setOnCheckedChangeListener((buttonView, isChecked) ->
                new BridgePreferences(requireContext()).setAiAssistEnabled(isChecked));

        binding.btnReplayOnboarding.setOnClickListener(v -> {
            viewModel.resetOnboardingForReplay();
            Navigation.findNavController(requireView()).navigate(R.id.onboardingFragment);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
