package com.example.bridge.ui.languages;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.R;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.data.repository.ModelManagerRepository;
import com.example.databinding.BottomSheetLanguagePickerBinding;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reusable bottom sheet for searching and choosing a source or target language.
 * Displays live offline pack download statuses and returns the selection via Fragment Result API.
 */
public class LanguagePickerBottomSheet extends BottomSheetDialogFragment {

    public static final String REQUEST_KEY = "language_picker_result";
    public static final String RESULT_CODE = "selected_language_code";
    public static final String RESULT_IS_SOURCE = "is_source_selection";

    private static final String ARG_IS_SOURCE = "arg_is_source";
    private static final String ARG_SELECTED_CODE = "arg_selected_code";
    private static final String ARG_ALLOW_AUTO = "arg_allow_auto";

    private BottomSheetLanguagePickerBinding binding;
    private LanguageListAdapter adapter;
    private boolean isSource;
    private boolean allowAutoDetect;

    public static LanguagePickerBottomSheet newInstance(boolean isSource, String selectedCode) {
        return newInstance(isSource, selectedCode, isSource);
    }

    public static LanguagePickerBottomSheet newInstance(
            boolean isSource, String selectedCode, boolean allowAutoDetect) {
        LanguagePickerBottomSheet sheet = new LanguagePickerBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IS_SOURCE, isSource);
        args.putString(ARG_SELECTED_CODE, selectedCode);
        args.putBoolean(ARG_ALLOW_AUTO, allowAutoDetect);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = BottomSheetLanguagePickerBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Bundle args = getArguments();
        isSource = args != null && args.getBoolean(ARG_IS_SOURCE, true);
        allowAutoDetect = args != null && args.getBoolean(ARG_ALLOW_AUTO, isSource);
        String selectedCode = args != null
                ? args.getString(ARG_SELECTED_CODE, LanguageRegistry.DEFAULT_SOURCE_CODE)
                : LanguageRegistry.DEFAULT_SOURCE_CODE;

        binding.tvPickerTitle.setText(
                isSource ? R.string.picker_title_source : R.string.picker_title_target);

        adapter = new LanguageListAdapter(selectedCode, item -> {
            Bundle result = new Bundle();
            result.putString(RESULT_CODE, item.getCode());
            result.putBoolean(RESULT_IS_SOURCE, isSource);
            getParentFragmentManager().setFragmentResult(REQUEST_KEY, result);
            dismiss();
        });

        binding.rvLanguages.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLanguages.setAdapter(adapter);
        updateList("");

        ModelManagerRepository modelRepository = new ModelManagerRepository(requireContext());
        modelRepository.getAllPacks().observe(getViewLifecycleOwner(), packs -> {
            if (packs == null) {
                return;
            }
            Map<String, String> statusMap = new HashMap<>();
            for (LanguagePackEntity pack : packs) {
                statusMap.put(pack.getLanguageCode(), pack.getDownloadStatus());
            }
            adapter.updatePackStatuses(statusMap);
        });
        modelRepository.refreshModelStatuses();

        binding.etLanguageSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateList(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void updateList(String query) {
        List<LanguageItem> filtered = LanguageRegistry.search(query, allowAutoDetect);
        adapter.submitList(filtered);
        binding.tvPickerEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
