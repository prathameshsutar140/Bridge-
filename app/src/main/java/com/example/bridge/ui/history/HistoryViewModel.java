package com.example.bridge.ui.history;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.repository.TranslationHistoryRepository;

import java.util.List;

/**
 * ViewModel exposing searchable LiveData lists for History, Favorites, and Dashboard recent items.
 */
public class HistoryViewModel extends AndroidViewModel {

    private final TranslationHistoryRepository repository;
    private final MutableLiveData<String> searchQuery = new MutableLiveData<>("");

    private final LiveData<List<TranslationHistoryEntity>> historyList;
    private final LiveData<List<TranslationHistoryEntity>> favoritesList;
    private final LiveData<List<TranslationHistoryEntity>> recentHistory;

    public HistoryViewModel(@NonNull Application application) {
        super(application);
        this.repository = new TranslationHistoryRepository(application);
        this.historyList = Transformations.switchMap(searchQuery, repository::searchHistory);
        this.favoritesList = Transformations.switchMap(searchQuery, repository::searchFavorites);
        this.recentHistory = repository.getRecentHistory(3);
    }

    public void setSearchQuery(String query) {
        searchQuery.setValue(query != null ? query : "");
    }

    public LiveData<List<TranslationHistoryEntity>> getHistoryList() {
        return historyList;
    }

    public LiveData<List<TranslationHistoryEntity>> getFavoritesList() {
        return favoritesList;
    }

    public LiveData<List<TranslationHistoryEntity>> getRecentHistory() {
        return recentHistory;
    }

    public void toggleFavorite(TranslationHistoryEntity item) {
        repository.updateFavorite(item.getId(), !item.isFavorite());
    }

    public void deleteItem(TranslationHistoryEntity item) {
        repository.deleteById(item.getId());
    }

    public void clearAllHistory() {
        repository.deleteAll();
    }
}
