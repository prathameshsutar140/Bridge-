package com.example.bridge.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import com.example.bridge.cloud.CloudSyncRepository;
import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.TranslationHistoryDao;
import com.example.bridge.data.local.TranslationHistoryEntity;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Repository mediating access to the local Room translation history database
 * with optional authenticated Cloud Firestore sync.
 */
public class TranslationHistoryRepository {

    public interface InsertCallback {
        void onInserted(long rowId);
    }

    private final TranslationHistoryDao historyDao;
    private final CloudSyncRepository cloudSyncRepository;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    public TranslationHistoryRepository(Context context) {
        this.historyDao = BridgeDatabase.getInstance(context).translationHistoryDao();
        this.cloudSyncRepository = new CloudSyncRepository(context);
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
            entity.setId(id);
            cloudSyncRepository.syncTranslationUpsertIfSignedIn(entity);
            if (callback != null) {
                mainHandler.post(() -> callback.onInserted(id));
            }
        });
    }

    public void updateFavorite(long id, boolean isFavorite) {
        executorService.execute(() -> {
            historyDao.updateFavorite(id, isFavorite);
            TranslationHistoryEntity updated = historyDao.getByIdSync(id);
            cloudSyncRepository.syncTranslationFavoriteIfSignedIn(updated, isFavorite);
        });
    }

    public void deleteById(long id) {
        executorService.execute(() -> {
            TranslationHistoryEntity existing = historyDao.getByIdSync(id);
            historyDao.deleteById(id);
            cloudSyncRepository.syncTranslationDeleteIfSignedIn(existing);
        });
    }

    public void deleteAll() {
        executorService.execute(() -> {
            List<TranslationHistoryEntity> all = historyDao.getAllHistorySync();
            historyDao.deleteAll();
            for (TranslationHistoryEntity item : all) {
                cloudSyncRepository.syncTranslationDeleteIfSignedIn(item);
            }
        });
    }
}
