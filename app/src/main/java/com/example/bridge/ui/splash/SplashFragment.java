package com.example.bridge.ui.splash;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.databinding.FragmentSplashBinding;

/**
 * Animated splash screen that routes users to Onboarding, Language Setup,
 * or directly to the Home Dashboard depending on saved preferences.
 */
public class SplashFragment extends Fragment {

    private static final long SPLASH_DELAY_MS = 1350L;

    private FragmentSplashBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable navigationRunnable;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentSplashBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        BridgeViewModel viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);

        // Lightweight fade and subtle scale-up animation for the BRIDGE emblem
        binding.splashLogoContainer.setAlpha(0f);
        binding.splashLogoContainer.setScaleX(0.92f);
        binding.splashLogoContainer.setScaleY(0.92f);
        binding.splashLogoContainer.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(550L)
                .start();

        navigationRunnable = () -> {
            if (!isAdded() || getView() == null) {
                return;
            }
            int destinationId;
            if (!viewModel.isOnboardingDone()) {
                destinationId = R.id.onboardingFragment;
            } else if (!viewModel.isLanguageSetupDone()) {
                destinationId = R.id.languageSetupFragment;
            } else {
                destinationId = R.id.homeFragment;
            }

            NavOptions navOptions = new NavOptions.Builder()
                    .setPopUpTo(R.id.splashFragment, true)
                    .build();
            Navigation.findNavController(requireView()).navigate(destinationId, null, navOptions);
        };

        handler.postDelayed(navigationRunnable, SPLASH_DELAY_MS);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (navigationRunnable != null) {
            handler.removeCallbacks(navigationRunnable);
        }
        binding = null;
    }
}
