package com.example.bridge.ui.packs;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.databinding.ItemLanguagePackBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying offline language packs with live status and download/delete buttons.
 */
public class LanguagePacksAdapter extends RecyclerView.Adapter<LanguagePacksAdapter.PackViewHolder> {

    public interface OnPackActionListener {
        void onDownloadClicked(LanguagePackEntity pack);

        void onDeleteClicked(LanguagePackEntity pack);
    }

    private final List<LanguagePackEntity> packs = new ArrayList<>();
    private final OnPackActionListener listener;

    public LanguagePacksAdapter(OnPackActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<LanguagePackEntity> newPacks) {
        packs.clear();
        if (newPacks != null) {
            packs.addAll(newPacks);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PackViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLanguagePackBinding binding = ItemLanguagePackBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new PackViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull PackViewHolder holder, int position) {
        LanguagePackEntity pack = packs.get(position);
        ItemLanguagePackBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();

        LanguageItem item = LanguageRegistry.getByCode(pack.getLanguageCode());
        b.tvPackEnglish.setText(item.getEnglishName());
        b.tvPackNative.setText(item.getNativeName());

        String caps = (item.isSupportsSpeechRecognition() ? "Speech ✓" : "Speech —")
                + " • " + (item.isSupportsTts() ? "TTS ✓" : "TTS —")
                + " • " + (item.isSupportsOnDeviceOcr() ? "OCR ✓" : "OCR Cloud");
        b.tvPackCaps.setText(caps);

        String status = pack.getDownloadStatus();
        if (LanguagePackEntity.STATUS_DOWNLOADED.equals(status)) {
            b.tvPackStatus.setText(R.string.packs_status_downloaded);
            b.tvPackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.bridge_success));
            b.btnPackDownload.setVisibility(View.GONE);
            b.btnPackDelete.setVisibility(View.VISIBLE);
            b.progressPackDownloading.setVisibility(View.GONE);
        } else if (LanguagePackEntity.STATUS_DOWNLOADING.equals(status)) {
            b.tvPackStatus.setText(R.string.packs_status_downloading);
            b.tvPackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.bridge_cyan));
            b.btnPackDownload.setVisibility(View.GONE);
            b.btnPackDelete.setVisibility(View.GONE);
            b.progressPackDownloading.setVisibility(View.VISIBLE);
        } else if (LanguagePackEntity.STATUS_FAILED.equals(status)) {
            b.tvPackStatus.setText(R.string.packs_status_failed);
            b.tvPackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.bridge_error));
            b.btnPackDownload.setVisibility(View.VISIBLE);
            b.btnPackDelete.setVisibility(View.GONE);
            b.progressPackDownloading.setVisibility(View.GONE);
        } else if (LanguagePackEntity.STATUS_UNSUPPORTED.equals(status)) {
            b.tvPackStatus.setText(R.string.packs_status_unsupported);
            b.tvPackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.bridge_warning));
            b.btnPackDownload.setVisibility(View.GONE);
            b.btnPackDelete.setVisibility(View.GONE);
            b.progressPackDownloading.setVisibility(View.GONE);
        } else {
            b.tvPackStatus.setText(R.string.packs_status_not_downloaded);
            b.tvPackStatus.setTextColor(ContextCompat.getColor(ctx, R.color.bridge_warning));
            b.btnPackDownload.setVisibility(View.VISIBLE);
            b.btnPackDelete.setVisibility(View.GONE);
            b.progressPackDownloading.setVisibility(View.GONE);
        }

        b.btnPackDownload.setOnClickListener(v -> listener.onDownloadClicked(pack));
        b.btnPackDelete.setOnClickListener(v -> listener.onDeleteClicked(pack));
    }

    @Override
    public int getItemCount() {
        return packs.size();
    }

    static class PackViewHolder extends RecyclerView.ViewHolder {
        final ItemLanguagePackBinding binding;

        PackViewHolder(ItemLanguagePackBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
