package com.example.bridge.ui.packs;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.R;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.example.databinding.FragmentLanguagePacksBinding;

/**
 * Offline Language Pack Manager screen allowing users to inspect installed models,
 * download packs with Wi-Fi recommendation, and delete unused models.
 */
public class LanguagePacksFragment extends Fragment implements LanguagePacksAdapter.OnPackActionListener {

    private FragmentLanguagePacksBinding binding;
    private LanguagePacksViewModel viewModel;
    private LanguagePacksAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentLanguagePacksBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(LanguagePacksViewModel.class);

        adapter = new LanguagePacksAdapter(this);
        binding.rvLanguagePacks.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvLanguagePacks.setAdapter(adapter);

        binding.switchPacksWifiOnly.setChecked(viewModel.isWifiOnlyDownloads());
        updateNetworkBanner();

        observeViewModel();
        setupListeners();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateNetworkBanner();
        if (viewModel != null) {
            viewModel.refreshModels();
        }
    }

    private void updateNetworkBanner() {
        if (!NetworkUtils.isOnline(requireContext())) {
            binding.tvPacksNetworkBadge.setText(R.string.packs_net_offline);
        } else if (NetworkUtils.isWifiConnected(requireContext())) {
            binding.tvPacksNetworkBadge.setText(R.string.packs_net_wifi);
        } else {
            binding.tvPacksNetworkBadge.setText(R.string.packs_net_cellular);
        }
    }

    private void observeViewModel() {
        viewModel.getFilteredPacks().observe(getViewLifecycleOwner(), packs -> {
            adapter.submitList(packs);
            boolean empty = packs == null || packs.isEmpty();
            binding.tvPacksEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        });

        viewModel.getDownloadedCount().observe(getViewLifecycleOwner(), count -> {
            int installed = count != null ? count : 0;
            binding.tvPacksInstalledCount.setText(getString(
                    R.string.packs_installed_count_format,
                    installed,
                    LanguageRegistry.getSupportedCount()));
        });

        viewModel.getActionMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty()) {
                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                viewModel.clearActionMessage();
            }
        });
    }

    private void setupListeners() {
        binding.btnPacksBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnPacksRefresh.setOnClickListener(v -> {
            updateNetworkBanner();
            viewModel.refreshModels();
        });

        binding.switchPacksWifiOnly.setOnCheckedChangeListener((buttonView, isChecked) ->
                viewModel.setWifiOnlyDownloads(isChecked));

        binding.etPacksSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.setSearchQuery(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.chipGroupPacksFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipFilterDownloaded)) {
                viewModel.setFilterMode(LanguagePacksViewModel.FilterMode.DOWNLOADED);
            } else if (checkedIds.contains(R.id.chipFilterAvailable)) {
                viewModel.setFilterMode(LanguagePacksViewModel.FilterMode.AVAILABLE);
            } else {
                viewModel.setFilterMode(LanguagePacksViewModel.FilterMode.ALL);
            }
        });
    }

    @Override
    public void onDownloadClicked(LanguagePackEntity pack) {
        viewModel.downloadPack(pack.getLanguageCode());
    }

    @Override
    public void onDeleteClicked(LanguagePackEntity pack) {
        String name = pack.getLanguageName() != null ? pack.getLanguageName() : pack.getLanguageCode();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.packs_delete_confirm_title, name))
                .setMessage(getString(R.string.packs_delete_confirm_msg, name))
                .setPositiveButton(R.string.packs_delete_confirm_btn,
                        (dialog, which) -> viewModel.deletePack(pack.getLanguageCode()))
                .setNegativeButton(R.string.history_cancel_btn, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
