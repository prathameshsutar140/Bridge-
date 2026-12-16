package com.example.bridge.ui.cloud;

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
import com.example.databinding.FragmentCloudSyncBinding;

/**
 * Cloud Backup & Sync screen providing Google Sign-In via Credential Manager,
 * real-time Firestore sync status, manual sync trigger, and safe sign-out.
 */
public class CloudSyncFragment extends Fragment {

    private FragmentCloudSyncBinding binding;
    private CloudSyncViewModel viewModel;
    private boolean ignoreSwitch = false;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentCloudSyncBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(CloudSyncViewModel.class);

        observeState();
        setupListeners();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null) {
            viewModel.refreshLocalCount();
        }
    }

    private void observeState() {
        viewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) {
                return;
            }
            binding.cardCloudSignedOut.setVisibility(state.signedIn ? View.GONE : View.VISIBLE);
            binding.cardCloudSignedIn.setVisibility(state.signedIn ? View.VISIBLE : View.GONE);

            binding.progressAuthLoading.setVisibility(state.authLoading ? View.VISIBLE : View.GONE);
            binding.btnGoogleSignIn.setEnabled(!state.authLoading);
            binding.btnCloudSignOut.setEnabled(!state.authLoading && !state.syncing);

            binding.tvCloudUserName.setText(state.displayName);
            binding.tvCloudUserEmail.setText(
                    state.email != null && !state.email.isEmpty() ? state.email : state.uid);
            binding.tvCloudLocalCount.setText(String.valueOf(state.localTranslations));
            binding.tvCloudTranslationsCount.setText(String.valueOf(state.cloudTranslations));
            binding.tvCloudConversationsCount.setText(String.valueOf(state.cloudConversations));

            ignoreSwitch = true;
            binding.switchAutoCloudSync.setChecked(state.autoSyncEnabled);
            ignoreSwitch = false;

            binding.tvCloudLastSync.setText(
                    getString(R.string.cloud_last_sync_format, state.lastSyncLabel));

            if (state.statusMessage != null && !state.statusMessage.isEmpty()) {
                binding.tvCloudStatus.setVisibility(View.VISIBLE);
                binding.tvCloudStatus.setText(state.statusMessage);
            } else {
                binding.tvCloudStatus.setVisibility(View.GONE);
            }

            binding.progressCloudSync.setVisibility(state.syncing ? View.VISIBLE : View.GONE);
            binding.btnCloudSyncNow.setEnabled(!state.syncing && !state.authLoading);
            binding.btnCloudSyncNow.setText(
                    state.syncing ? R.string.cloud_syncing : R.string.cloud_sync_now);

            if (state.errorMessage != null && !state.errorMessage.isEmpty()) {
                binding.cardCloudError.setVisibility(View.VISIBLE);
                binding.tvCloudError.setText(state.errorMessage);
            } else {
                binding.cardCloudError.setVisibility(View.GONE);
            }
        });
    }

    private void setupListeners() {
        binding.btnCloudBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnGoogleSignIn.setOnClickListener(v ->
                viewModel.signInWithGoogle(requireContext()));

        binding.btnCloudSyncNow.setOnClickListener(v ->
                viewModel.syncNow());

        binding.switchAutoCloudSync.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!ignoreSwitch) {
                viewModel.setAutoSyncEnabled(isChecked);
            }
        });

        binding.btnCloudSignOut.setOnClickListener(v ->
                viewModel.signOut(requireContext()));

        binding.btnCloudDismissError.setOnClickListener(v ->
                viewModel.clearError());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
