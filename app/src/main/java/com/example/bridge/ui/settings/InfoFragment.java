package com.example.bridge.ui.settings;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.example.R;
import com.example.databinding.FragmentInfoBinding;

/**
 * Displays Privacy Information or About & Feedback details for BRIDGE.
 */
public class InfoFragment extends Fragment {

    private FragmentInfoBinding binding;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentInfoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String infoType = getArguments() != null
                ? getArguments().getString("infoType", "about")
                : "about";

        boolean isPrivacy = "privacy".equals(infoType);
        binding.tvInfoTitle.setText(isPrivacy ? R.string.privacy_title : R.string.about_title);
        binding.tvInfoBody.setText(isPrivacy ? R.string.privacy_body : R.string.about_body);
        binding.ivInfoIcon.setImageResource(
                isPrivacy ? R.drawable.ic_shield_privacy : R.drawable.ic_info);
        binding.btnInfoFeedback.setVisibility(isPrivacy ? View.GONE : View.VISIBLE);

        binding.btnInfoBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.btnInfoFeedback.setOnClickListener(v -> sendFeedbackEmail());
    }

    private void sendFeedbackEmail() {
        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:"));
        intent.putExtra(Intent.EXTRA_SUBJECT, "BRIDGE Android Translator Feedback");
        if (intent.resolveActivity(requireActivity().getPackageManager()) != null) {
            startActivity(intent);
        } else {
            Toast.makeText(requireContext(), R.string.feedback_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
