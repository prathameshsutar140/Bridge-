package com.example.bridge.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.data.repository.ModelManagerRepository;
import com.example.bridge.ui.cloud.CloudSyncViewModel;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.history.HistoryViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentHomeBinding;
import com.google.android.material.color.MaterialColors;

/**
 * Main BRIDGE Home Dashboard showing the active language pair, network/offline status,
 * Cloud Sync status, translation mode cards, workspace shortcuts, and recent activity.
 */
public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private BridgeViewModel viewModel;
    private CloudSyncViewModel cloudSyncViewModel;
    private ModelManagerRepository modelManagerRepository;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);
        cloudSyncViewModel = new ViewModelProvider(requireActivity()).get(CloudSyncViewModel.class);
        modelManagerRepository = new ModelManagerRepository(requireContext());

        setupLanguagePickerListener();
        observeState();
        setupClickListeners();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshConnectivity();
        }
        refreshPairOfflineStatus();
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
                            viewModel.setSourceLanguage(code);
                        } else {
                            viewModel.setTargetLanguage(code);
                        }
                    }
                }
        );
    }

    private void observeState() {
        viewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvHomeSourceLang.setText(item.getEnglishName());
            binding.tvHomeSourceNative.setText(item.getNativeName());
            refreshPairOfflineStatus();
        });

        viewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvHomeTargetLang.setText(item.getEnglishName());
            binding.tvHomeTargetNative.setText(item.getNativeName());
            refreshPairOfflineStatus();
        });

        viewModel.getOnlineStatus().observe(getViewLifecycleOwner(), isOnline -> {
            boolean online = Boolean.TRUE.equals(isOnline);
            binding.tvNetworkStatus.setText(
                    online ? R.string.home_status_online : R.string.home_status_offline);
            int dotColor = ContextCompat.getColor(
                    requireContext(), online ? R.color.bridge_success : R.color.bridge_warning);
            binding.viewStatusDot.setBackgroundColor(dotColor);
        });

        cloudSyncViewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) {
                return;
            }
            if (state.signedIn) {
                String firstName = state.displayName.contains(" ")
                        ? state.displayName.substring(0, state.displayName.indexOf(' '))
                        : state.displayName;
                binding.tvHomeCloudStatus.setText(
                        getString(R.string.cloud_home_pill_on, firstName));
                int cyanColor = ContextCompat.getColor(requireContext(), R.color.bridge_cyan);
                binding.tvHomeCloudStatus.setTextColor(cyanColor);
                binding.ivHomeCloudIcon.setColorFilter(cyanColor);
            } else {
                binding.tvHomeCloudStatus.setText(R.string.cloud_home_pill_off);
                int mutedColor = MaterialColors.getColor(
                        binding.tvHomeCloudStatus,
                        R.attr.bridgeTextSecondary,
                        ContextCompat.getColor(requireContext(), R.color.bridge_text_secondary));
                binding.tvHomeCloudStatus.setTextColor(mutedColor);
                binding.ivHomeCloudIcon.setColorFilter(mutedColor);
            }
        });

        HistoryViewModel historyViewModel = new ViewModelProvider(this).get(HistoryViewModel.class);
        historyViewModel.getRecentHistory().observe(getViewLifecycleOwner(), recent -> {
            if (recent == null || recent.isEmpty()) {
                binding.tvRecentTitle.setText(R.string.home_recent_empty_title);
                binding.tvRecentDesc.setText(R.string.home_recent_empty_desc);
            } else {
                TranslationHistoryEntity latest = recent.get(0);
                LanguageItem src = LanguageRegistry.getByCode(latest.getSourceLanguage());
                LanguageItem tgt = LanguageRegistry.getByCode(latest.getTargetLanguage());
                binding.tvRecentTitle.setText(getString(
                        R.string.home_recent_summary_format,
                        src.getEnglishName(),
                        tgt.getEnglishName(),
                        recent.size()));
                binding.tvRecentDesc.setText(
                        latest.getSourceText() + "  →  " + latest.getTranslatedText());
            }
        });
    }

    private void setupClickListeners() {
        NavController navController = Navigation.findNavController(requireView());

        binding.btnHomeSettings.setOnClickListener(v ->
                navController.navigate(R.id.settingsFragment));

        binding.btnHomeCloudSync.setOnClickListener(v ->
                navController.navigate(R.id.cloudSyncFragment));

        binding.btnHomeSourceLanguage.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, viewModel.getSourceLanguage().getCode())
                        .show(getChildFragmentManager(), "home_source_picker"));

        binding.btnHomeTargetLanguage.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, viewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "home_target_picker"));

        binding.btnHomeSwapLanguages.setOnClickListener(v -> {
            if (!viewModel.swapLanguages()) {
                Toast.makeText(requireContext(),
                        R.string.swap_auto_warning,
                        Toast.LENGTH_SHORT).show();
            }
        });

        binding.cardModeText.setOnClickListener(v ->
                navController.navigate(R.id.textTranslatorFragment));

        binding.cardModeConversation.setOnClickListener(v ->
                navController.navigate(R.id.conversationTranslatorFragment));

        binding.cardModeVoice.setOnClickListener(v ->
                navController.navigate(R.id.voiceTranslatorFragment));

        binding.cardModeCamera.setOnClickListener(v ->
                navController.navigate(R.id.cameraTranslatorFragment));

        binding.cardToolHistory.setOnClickListener(v ->
                navController.navigate(R.id.historyFragment));

        binding.cardToolFavorites.setOnClickListener(v ->
                navController.navigate(R.id.favoritesFragment));

        binding.cardToolPacks.setOnClickListener(v ->
                navController.navigate(R.id.languagePacksFragment));

        binding.cardRecentTranslations.setOnClickListener(v ->
                navController.navigate(R.id.historyFragment));

        binding.tvHomePairOfflineStatus.setOnClickListener(v ->
                navController.navigate(R.id.languagePacksFragment));
    }

    private void refreshPairOfflineStatus() {
        if (binding == null || viewModel == null || modelManagerRepository == null) {
            return;
        }
        String src = viewModel.getSourceLanguage().getCode();
        String tgt = viewModel.getTargetLanguage().getCode();
        modelManagerRepository.checkPairOfflineReady(src, tgt, (offlineReady, supportedPair, detailLabel) -> {
            if (binding == null || !isAdded()) {
                return;
            }
            binding.tvHomePairOfflineStatus.setText(
                    getString(R.string.pair_offline_tap_to_manage, detailLabel));
            int colorRes = offlineReady
                    ? R.color.bridge_success
                    : (supportedPair ? R.color.bridge_warning : R.color.bridge_error);
            binding.tvHomePairOfflineStatus.setTextColor(
                    ContextCompat.getColor(requireContext(), colorRes));
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
