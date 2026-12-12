package com.example.bridge.ui.setup;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.bridge.ui.languages.LanguagePickerBottomSheet;
import com.example.databinding.FragmentLanguageSetupBinding;

/**
 * First-time Language Setup screen allowing users to configure their default
 * source and target languages before entering the Home Dashboard.
 */
public class LanguageSetupFragment extends Fragment {

    private FragmentLanguageSetupBinding binding;
    private BridgeViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentLanguageSetupBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);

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

        viewModel.getSourceLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvSetupSourceName.setText(item.getEnglishName());
            binding.tvSetupSourceNative.setText(item.getNativeName());
            binding.tvSetupSourceCaps.setText(formatCapabilities(item));
        });

        viewModel.getTargetLanguageCode().observe(getViewLifecycleOwner(), code -> {
            LanguageItem item = LanguageRegistry.getByCode(code);
            binding.tvSetupTargetName.setText(item.getEnglishName());
            binding.tvSetupTargetNative.setText(item.getNativeName());
            binding.tvSetupTargetCaps.setText(formatCapabilities(item));
        });

        binding.cardSetupSource.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(true, viewModel.getSourceLanguage().getCode())
                        .show(getChildFragmentManager(), "setup_source_picker"));

        binding.cardSetupTarget.setOnClickListener(v ->
                LanguagePickerBottomSheet.newInstance(false, viewModel.getTargetLanguage().getCode())
                        .show(getChildFragmentManager(), "setup_target_picker"));

        binding.btnSetupSwap.setOnClickListener(v -> {
            if (!viewModel.swapLanguages()) {
                Toast.makeText(requireContext(),
                        "Auto-Detect cannot be set as the target language.",
                        Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnSetupContinue.setOnClickListener(v -> {
            viewModel.markLanguageSetupDone();
            NavOptions navOptions = new NavOptions.Builder()
                    .setPopUpTo(R.id.languageSetupFragment, true)
                    .build();
            Navigation.findNavController(requireView())
                    .navigate(R.id.homeFragment, null, navOptions);
        });
    }

    private String formatCapabilities(LanguageItem item) {
        if (item.isAutoDetect()) {
            return "Automatic source language identification";
        }
        return "Speech: " + (item.isSupportsSpeechRecognition() ? "Supported" : "Limited")
                + "  •  TTS: " + (item.isSupportsTts() ? "Supported" : "Limited")
                + "  •  OCR: " + (item.isSupportsOnDeviceOcr() ? "On-device" : "Phase 5 Cloud");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
