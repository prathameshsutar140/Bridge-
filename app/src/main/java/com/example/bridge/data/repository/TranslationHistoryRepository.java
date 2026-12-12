package com.example.bridge.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.TranslationHistoryDao;
import com.example.bridge.data.local.TranslationHistoryEntity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Repository mediating access to the local Room translation history database.
 * All write operations execute on a background ExecutorService off the main thread.
 */
public class TranslationHistoryRepository {

    public interface InsertCallback {
        void onInserted(long rowId);
    }

    private final TranslationHistoryDao historyDao;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    public TranslationHistoryRepository(Context context) {
        this.historyDao = BridgeDatabase.getInstance(context).translationHistoryDao();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public LiveData<List<TranslationHistoryEntity>> getAllHistory() {
        return historyDao.getAllHistory();
    }

    public LiveData<List<TranslationHistoryEntity>> getRecentHistory(int limit) {
        return historyDao.getRecentHistory(limit);
    }

    public LiveData<List<TranslationHistoryEntity>> searchHistory(String query) {
        if (query == null || query.trim().isEmpty()) {
            return historyDao.getAllHistory();
        }
        return historyDao.searchHistory(query.trim());
    }

    public LiveData<List<TranslationHistoryEntity>> getFavorites() {
        return historyDao.getFavorites();
    }

    public LiveData<List<TranslationHistoryEntity>> searchFavorites(String query) {
        if (query == null || query.trim().isEmpty()) {
            return historyDao.getFavorites();
        }
        return historyDao.searchFavorites(query.trim());
    }

    public void insert(TranslationHistoryEntity entity, InsertCallback callback) {
        executorService.execute(() -> {
            long id = historyDao.insert(entity);
            if (callback != null) {
                mainHandler.post(() -> callback.onInserted(id));
            }
        });
    }

    public void updateFavorite(long id, boolean isFavorite) {
        executorService.execute(() -> historyDao.updateFavorite(id, isFavorite));
    }

    public void deleteById(long id) {
        executorService.execute(() -> historyDao.deleteById(id));
    }

    public void deleteAll() {
        executorService.execute(historyDao::deleteAll);
    }
}
