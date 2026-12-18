package com.example.bridge.ui.conversation;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.bridge.data.local.ConversationMessageEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.databinding.ItemConversationMessageBinding;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * RecyclerView adapter displaying dual-speaker conversation bubbles with original and
 * translated text, Play Speech button, and Manual Correction button.
 */
public class ConversationAdapter extends RecyclerView.Adapter<ConversationAdapter.MessageViewHolder> {

    public interface OnMessageActionListener {
        void onPlayTranslation(ConversationUiMessage message);

        void onEditMessage(ConversationUiMessage message);
    }

    private final List<ConversationUiMessage> messages = new ArrayList<>();
    private final OnMessageActionListener listener;

    public ConversationAdapter(OnMessageActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<ConversationUiMessage> items) {
        final List<ConversationUiMessage> updated = items != null
                ? new ArrayList<>(items)
                : new ArrayList<>();
        final List<ConversationUiMessage> previous = new ArrayList<>(messages);
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return previous.size();
            }

            @Override
            public int getNewListSize() {
                return updated.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return previous.get(oldItemPosition).getLocalId()
                        == updated.get(newItemPosition).getLocalId();
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                ConversationUiMessage o = previous.get(oldItemPosition);
                ConversationUiMessage n = updated.get(newItemPosition);
                return o.getSpeakerRole() == n.getSpeakerRole()
                        && Objects.equals(o.getOriginalText(), n.getOriginalText())
                        && Objects.equals(o.getTranslatedText(), n.getTranslatedText())
                        && Objects.equals(o.getEngineUsed(), n.getEngineUsed());
            }
        });
        messages.clear();
        messages.addAll(updated);
        diffResult.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public MessageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemConversationMessageBinding binding = ItemConversationMessageBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new MessageViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull MessageViewHolder holder, int position) {
        ConversationUiMessage msg = messages.get(position);
        ItemConversationMessageBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();

        boolean isSpeakerA = msg.getSpeakerRole() == ConversationMessageEntity.SPEAKER_A;
        int accentColor = ContextCompat.getColor(
                ctx, isSpeakerA ? R.color.bridge_cyan : R.color.bridge_violet);

        LinearLayout.LayoutParams cardParams =
                (LinearLayout.LayoutParams) b.cardConversationBubble.getLayoutParams();
        if (isSpeakerA) {
            cardParams.setMarginStart(0);
            cardParams.setMarginEnd(dpToPx(ctx, 28));
        } else {
            cardParams.setMarginStart(dpToPx(ctx, 28));
            cardParams.setMarginEnd(0);
        }
        b.cardConversationBubble.setLayoutParams(cardParams);
        b.cardConversationBubble.setStrokeColor(accentColor);

        LanguageItem src = LanguageRegistry.getByCode(msg.getSourceLanguage());
        LanguageItem tgt = LanguageRegistry.getByCode(msg.getTargetLanguage());
        String speakerTitle = ctx.getString(
                isSpeakerA ? R.string.conv_speaker_a : R.string.conv_speaker_b);

        b.tvMsgHeader.setText(ctx.getString(
                R.string.conv_msg_header_format,
                speakerTitle,
                src.getEnglishName(),
                tgt.getEnglishName()));
        b.tvMsgHeader.setTextColor(accentColor);
        b.tvMsgEngine.setText(msg.getEngineUsed() != null ? msg.getEngineUsed() : "");
        b.tvMsgOriginal.setText(msg.getOriginalText());
        b.tvMsgTranslated.setText(msg.getTranslatedText());

        b.btnMsgPlay.setTextColor(accentColor);
        b.btnMsgPlay.setOnClickListener(v -> {
            if (listener != null) {
                listener.onPlayTranslation(msg);
            }
        });

        b.btnMsgEdit.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEditMessage(msg);
            }
        });
    }

    private int dpToPx(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static class MessageViewHolder extends RecyclerView.ViewHolder {
        final ItemConversationMessageBinding binding;

        MessageViewHolder(ItemConversationMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
