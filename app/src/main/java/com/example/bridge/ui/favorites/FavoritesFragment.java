package com.example.bridge.ui.favorites;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.ui.history.HistoryAdapter;
import com.example.bridge.ui.history.HistoryViewModel;
import com.example.databinding.FragmentHistoryListBinding;

/**
 * Displays starred favorite translations stored locally in Room.
 */
public class FavoritesFragment extends Fragment implements HistoryAdapter.OnHistoryActionListener {

    private FragmentHistoryListBinding binding;
    private HistoryViewModel viewModel;
    private HistoryAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentHistoryListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HistoryViewModel.class);

        binding.tvListTitle.setText(R.string.favorites_title);
        binding.etListSearch.setHint(R.string.favorites_search_hint);
        binding.tvListEmptyTitle.setText(R.string.favorites_empty_title);
        binding.tvListEmptyDesc.setText(R.string.favorites_empty_desc);
        binding.ivListEmptyIcon.setImageResource(R.drawable.ic_favorite);
        binding.btnListClearAll.setVisibility(View.GONE);

        adapter = new HistoryAdapter(this);
        binding.rvHistoryList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvHistoryList.setAdapter(adapter);

        viewModel.getFavoritesList().observe(getViewLifecycleOwner(), list -> {
            adapter.submitList(list);
            boolean empty = list == null || list.isEmpty();
            binding.cardListEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        });

        binding.btnListBack.setOnClickListener(v ->
                Navigation.findNavController(requireView()).navigateUp());

        binding.etListSearch.addTextChangedListener(new TextWatcher() {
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
    }

    @Override
    public void onCopy(TranslationHistoryEntity item) {
        ClipboardManager clipboard = (ClipboardManager)
                requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("BRIDGE Favorite", item.getTranslatedText()));
            Toast.makeText(requireContext(), R.string.text_copied, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onToggleFavorite(TranslationHistoryEntity item) {
        viewModel.toggleFavorite(item);
    }

    @Override
    public void onDelete(TranslationHistoryEntity item) {
        viewModel.deleteItem(item);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
