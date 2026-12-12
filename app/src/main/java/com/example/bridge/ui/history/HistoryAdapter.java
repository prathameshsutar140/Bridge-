package com.example.bridge.ui.history;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.databinding.ItemHistoryRowBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter for Translation History and Favorites items.
 */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {

    public interface OnHistoryActionListener {
        void onCopy(TranslationHistoryEntity item);

        void onToggleFavorite(TranslationHistoryEntity item);

        void onDelete(TranslationHistoryEntity item);
    }

    private final List<TranslationHistoryEntity> items = new ArrayList<>();
    private final OnHistoryActionListener listener;

    public HistoryAdapter(OnHistoryActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<TranslationHistoryEntity> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemHistoryRowBinding binding = ItemHistoryRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new HistoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryViewHolder holder, int position) {
        TranslationHistoryEntity entity = items.get(position);
        ItemHistoryRowBinding b = holder.binding;

        LanguageItem src = LanguageRegistry.getByCode(entity.getSourceLanguage());
        LanguageItem tgt = LanguageRegistry.getByCode(entity.getTargetLanguage());
        b.tvHistoryLangPair.setText(src.getEnglishName() + " → " + tgt.getEnglishName());

        CharSequence relativeTime = DateUtils.getRelativeTimeSpanString(
                entity.getCreatedAt(),
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS);
        b.tvHistoryTimestamp.setText(relativeTime);

        b.tvHistorySourceText.setText(entity.getSourceText());
        b.tvHistoryTranslatedText.setText(entity.getTranslatedText());
        b.tvHistoryEngine.setText(entity.getTranslationEngine());

        b.btnHistoryFavorite.setImageResource(
                entity.isFavorite() ? R.drawable.ic_favorite : R.drawable.ic_star_outline);

        b.btnHistoryCopy.setOnClickListener(v -> listener.onCopy(entity));
        b.btnHistoryFavorite.setOnClickListener(v -> listener.onToggleFavorite(entity));
        b.btnHistoryDelete.setOnClickListener(v -> listener.onDelete(entity));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class HistoryViewHolder extends RecyclerView.ViewHolder {
        final ItemHistoryRowBinding binding;

        HistoryViewHolder(ItemHistoryRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
