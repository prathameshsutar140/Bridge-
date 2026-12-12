package com.example.bridge.ui.onboarding;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;
import androidx.viewpager2.widget.ViewPager2;

import com.example.R;
import com.example.bridge.ui.common.BridgeViewModel;
import com.example.databinding.FragmentOnboardingBinding;

import java.util.Arrays;
import java.util.List;

/**
 * Three-step onboarding screen introducing BRIDGE's multilingual, offline,
 * and privacy-first capabilities.
 */
public class OnboardingFragment extends Fragment {

    private FragmentOnboardingBinding binding;
    private BridgeViewModel viewModel;
    private List<OnboardingPage> pages;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentOnboardingBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(BridgeViewModel.class);

        pages = Arrays.asList(
                new OnboardingPage(
                        R.string.onboarding_title_1,
                        R.string.onboarding_desc_1,
                        R.drawable.img_onboarding_connect,
                        R.drawable.ic_translate
                ),
                new OnboardingPage(
                        R.string.onboarding_title_2,
                        R.string.onboarding_desc_2,
                        R.drawable.img_bridge_hero,
                        R.drawable.ic_offline_pack
                ),
                new OnboardingPage(
                        R.string.onboarding_title_3,
                        R.string.onboarding_desc_3,
                        R.drawable.img_onboarding_connect,
                        R.drawable.ic_shield_privacy
                )
        );

        OnboardingAdapter adapter = new OnboardingAdapter(pages);
        binding.viewPagerOnboarding.setAdapter(adapter);
        renderDots(0);

        binding.viewPagerOnboarding.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                if (binding == null) {
                    return;
                }
                renderDots(position);
                boolean isLastPage = position == pages.size() - 1;
                binding.btnOnboardingNext.setText(
                        isLastPage ? R.string.onboarding_get_started : R.string.onboarding_next);
                binding.btnSkipOnboarding.setVisibility(isLastPage ? View.INVISIBLE : View.VISIBLE);
            }
        });

        binding.btnSkipOnboarding.setOnClickListener(v -> finishOnboarding());

        binding.btnOnboardingNext.setOnClickListener(v -> {
            int current = binding.viewPagerOnboarding.getCurrentItem();
            if (current < pages.size() - 1) {
                binding.viewPagerOnboarding.setCurrentItem(current + 1, true);
            } else {
                finishOnboarding();
            }
        });
    }

    private void renderDots(int activeIndex) {
        binding.layoutOnboardingDots.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int heightPx = (int) (8 * density);
        int marginPx = (int) (5 * density);

        for (int i = 0; i < pages.size(); i++) {
            View dot = new View(requireContext());
            int widthPx = (int) ((i == activeIndex ? 24 : 8) * density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(widthPx, heightPx);
            params.setMargins(marginPx, 0, marginPx, 0);
            dot.setLayoutParams(params);
            dot.setBackgroundResource(R.drawable.bg_cyan_violet_gradient);
            dot.setAlpha(i == activeIndex ? 1.0f : 0.30f);
            if (i != activeIndex) {
                dot.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.bridge_cyan));
            }
            binding.layoutOnboardingDots.addView(dot);
        }
    }

    private void finishOnboarding() {
        viewModel.markOnboardingDone();
        int destination = viewModel.isLanguageSetupDone()
                ? R.id.homeFragment
                : R.id.languageSetupFragment;

        NavOptions navOptions = new NavOptions.Builder()
                .setPopUpTo(R.id.onboardingFragment, true)
                .build();
        Navigation.findNavController(requireView()).navigate(destination, null, navOptions);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
