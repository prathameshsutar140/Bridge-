package com.example.bridge.ui.languages;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.bridge.data.model.LanguageItem;
import com.example.databinding.ItemLanguageRowBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying searchable languages with native names,
 * per-language capability summary (Speech, TTS, OCR), and model availability status.
 */
public class LanguageListAdapter extends RecyclerView.Adapter<LanguageListAdapter.LanguageViewHolder> {

    public interface OnLanguageClickListener {
        void onLanguageSelected(LanguageItem item);
    }

    private final List<LanguageItem> items = new ArrayList<>();
    private final String selectedCode;
    private final OnLanguageClickListener listener;

    public LanguageListAdapter(String selectedCode, OnLanguageClickListener listener) {
        this.selectedCode = selectedCode;
        this.listener = listener;
    }

    public void submitList(List<LanguageItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LanguageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLanguageRowBinding binding = ItemLanguageRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new LanguageViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull LanguageViewHolder holder, int position) {
        LanguageItem item = items.get(position);
        ItemLanguageRowBinding b = holder.binding;

        b.tvLanguageEnglish.setText(item.getEnglishName());
        b.tvLanguageNative.setText(item.getNativeName());
        b.tvLanguageCapabilities.setText(buildCapabilitiesText(item));

        switch (item.getModelStatus()) {
            case AUTO_DETECT:
                b.tvLanguageStatus.setText(R.string.model_status_auto);
                b.tvLanguageStatus.setTextColor(
                        ContextCompat.getColor(b.getRoot().getContext(), R.color.bridge_violet));
                break;
            case DOWNLOADED:
                b.tvLanguageStatus.setText(R.string.model_status_ready);
                b.tvLanguageStatus.setTextColor(
                        ContextCompat.getColor(b.getRoot().getContext(), R.color.bridge_success));
                break;
            case NOT_DOWNLOADED:
            default:
                b.tvLanguageStatus.setText(R.string.model_status_not_downloaded);
                b.tvLanguageStatus.setTextColor(
                        ContextCompat.getColor(b.getRoot().getContext(), R.color.bridge_warning));
                break;
        }

        boolean isSelected = item.getCode().equals(selectedCode);
        b.ivLanguageSelected.setVisibility(isSelected ? View.VISIBLE : View.GONE);
        b.cardLanguageRow.setStrokeWidth(isSelected ? 3 : 1);

        b.cardLanguageRow.setOnClickListener(v -> {
            if (listener != null) {
                listener.onLanguageSelected(item);
            }
        });
    }

    private String buildCapabilitiesText(LanguageItem item) {
        if (item.isAutoDetect()) {
            return "Detects text language automatically";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(item.isSupportsSpeechRecognition() ? "Speech ✓" : "Speech —");
        sb.append("  •  ");
        sb.append(item.isSupportsTts() ? "TTS ✓" : "TTS —");
        sb.append("  •  ");
        sb.append(item.isSupportsOnDeviceOcr() ? "OCR ✓" : "OCR Cloud/Phase 5");
        return sb.toString();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class LanguageViewHolder extends RecyclerView.ViewHolder {
        final ItemLanguageRowBinding binding;

        LanguageViewHolder(ItemLanguageRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
