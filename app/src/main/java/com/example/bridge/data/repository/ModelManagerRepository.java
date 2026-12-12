package com.example.bridge.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.LanguagePackDao;
import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.model.LanguageItem;
import com.example.bridge.data.registry.LanguageRegistry;
import com.example.bridge.utils.NetworkUtils;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coordinates Google ML Kit RemoteModelManager with Room's language_packs table.
 * Handles real model availability checks, Wi-Fi-aware downloads, and deletion of unused models.
 */
public class ModelManagerRepository {

    public interface ModelActionCallback {
        void onSuccess(String message);

        void onError(String errorMessage);
    }

    public interface PairReadinessCallback {
        void onResult(boolean offlineReady, boolean supportedPair, String detailLabel);
    }

    private final Context appContext;
    private final LanguagePackDao packDao;
    private final RemoteModelManager remoteModelManager;
    private final ExecutorService executorService;
    private final Handler mainHandler;
    private final Set<String> downloadingCodes = ConcurrentHashMap.newKeySet();

    public ModelManagerRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.packDao = BridgeDatabase.getInstance(appContext).languagePackDao();
        this.remoteModelManager = RemoteModelManager.getInstance();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public LiveData<List<LanguagePackEntity>> getAllPacks() {
        return packDao.getAllPacks();
    }

    public LiveData<Integer> getDownloadedCount() {
        return packDao.getDownloadedCount();
    }

    /**
     * Queries ML Kit for all models currently downloaded on this device and syncs them into Room.
     */
    public void refreshModelStatuses() {
        remoteModelManager.getDownloadedModels(TranslateRemoteModel.class)
                .addOnSuccessListener(models -> {
                    Set<String> downloadedCodes = new HashSet<>();
                    if (models != null) {
                        for (TranslateRemoteModel model : models) {
                            downloadedCodes.add(model.getLanguage());
                        }
                    }
                    syncToDatabase(downloadedCodes);
                })
                .addOnFailureListener(e -> syncToDatabase(Collections.emptySet()));
    }

    private void syncToDatabase(Set<String> downloadedMlCodes) {
        executorService.execute(() -> {
            long now = System.currentTimeMillis();
            List<LanguageItem> languages = LanguageRegistry.getAllSupportedLanguages(false);
            List<LanguagePackEntity> entities = new ArrayList<>(languages.size());

            for (LanguageItem item : languages) {
                String code = item.getCode();
                String mlCode = TranslateLanguage.fromLanguageTag(code);
                String status;
                if (downloadingCodes.contains(code)) {
                    status = LanguagePackEntity.STATUS_DOWNLOADING;
                } else if (mlCode == null) {
                    status = LanguagePackEntity.STATUS_UNSUPPORTED;
                } else if (downloadedMlCodes.contains(mlCode)) {
                    status = LanguagePackEntity.STATUS_DOWNLOADED;
                } else {
                    status = LanguagePackEntity.STATUS_NOT_DOWNLOADED;
                }
                entities.add(new LanguagePackEntity(code, item.getEnglishName(), status, now));
            }
            packDao.upsertAll(entities);
        });
    }

    public void downloadModel(String languageCode, boolean wifiOnly, ModelActionCallback callback) {
        String mlCode = TranslateLanguage.fromLanguageTag(languageCode);
        LanguageItem item = LanguageRegistry.getByCode(languageCode);

        if (mlCode == null) {
            postError(callback, item.getEnglishName() + " is not available as an offline ML Kit model.");
            return;
        }
        if (!NetworkUtils.isOnline(appContext)) {
            postError(callback, "No internet connection. Connect to Wi-Fi or mobile data to download "
                    + item.getEnglishName() + ".");
            return;
        }
        if (wifiOnly && !NetworkUtils.isWifiConnected(appContext)) {
            postError(callback, "Wi-Fi Only mode is enabled. Connect to Wi-Fi or turn off Wi-Fi Only to download on mobile data.");
            return;
        }

        downloadingCodes.add(languageCode);
        updatePackStatus(languageCode, item.getEnglishName(), LanguagePackEntity.STATUS_DOWNLOADING);

        TranslateRemoteModel model = new TranslateRemoteModel.Builder(mlCode).build();
        DownloadConditions.Builder conditionsBuilder = new DownloadConditions.Builder();
        if (wifiOnly) {
            conditionsBuilder.requireWifi();
        }

        remoteModelManager.download(model, conditionsBuilder.build())
                .addOnSuccessListener(unused -> {
                    downloadingCodes.remove(languageCode);
                    updatePackStatus(languageCode, item.getEnglishName(), LanguagePackEntity.STATUS_DOWNLOADED);
                    postSuccess(callback, item.getEnglishName() + " offline pack downloaded.");
                })
                .addOnFailureListener(e -> {
                    downloadingCodes.remove(languageCode);
                    updatePackStatus(languageCode, item.getEnglishName(), LanguagePackEntity.STATUS_FAILED);
                    String detail = (e != null && e.getMessage() != null)
                            ? e.getMessage()
                            : "Download interrupted";
                    postError(callback, "Failed to download " + item.getEnglishName() + ": " + detail);
                });
    }

    public void deleteModel(String languageCode, ModelActionCallback callback) {
        String mlCode = TranslateLanguage.fromLanguageTag(languageCode);
        LanguageItem item = LanguageRegistry.getByCode(languageCode);

        if (mlCode == null) {
            postError(callback, "This language does not have a local model to delete.");
            return;
        }

        TranslateRemoteModel model = new TranslateRemoteModel.Builder(mlCode).build();
        remoteModelManager.deleteDownloadedModel(model)
                .addOnSuccessListener(unused -> {
                    updatePackStatus(languageCode, item.getEnglishName(), LanguagePackEntity.STATUS_NOT_DOWNLOADED);
                    postSuccess(callback, item.getEnglishName() + " offline pack removed.");
                })
                .addOnFailureListener(e -> {
                    String detail = (e != null && e.getMessage() != null)
                            ? e.getMessage()
                            : "Unable to delete model";
                    postError(callback, "Could not delete " + item.getEnglishName() + ": " + detail);
                });
    }

    /**
     * Checks live ML Kit availability for the currently selected source/target pair.
     */
    public void checkPairOfflineReady(
            String sourceCode,
            String targetCode,
            PairReadinessCallback callback) {
        String mlTarget = TranslateLanguage.fromLanguageTag(targetCode);
        if (mlTarget == null) {
            mainHandler.post(() -> callback.onResult(false, false, "Target unsupported offline"));
            return;
        }

        if (LanguageRegistry.AUTO_CODE.equals(sourceCode)) {
            TranslateRemoteModel targetModel = new TranslateRemoteModel.Builder(mlTarget).build();
            remoteModelManager.isModelDownloaded(targetModel)
                    .addOnSuccessListener(targetReady -> {
                        boolean ready = Boolean.TRUE.equals(targetReady);
                        String label = ready
                                ? "Target Ready Offline • Auto-Detect Active"
                                : "Target Pack Not Downloaded";
                        callback.onResult(ready, true, label);
                    })
                    .addOnFailureListener(e ->
                            callback.onResult(false, true, "Offline status unavailable"));
            return;
        }

        String mlSource = TranslateLanguage.fromLanguageTag(sourceCode);
        if (mlSource == null) {
            mainHandler.post(() -> callback.onResult(false, false, "Source unsupported offline"));
            return;
        }

        TranslateRemoteModel sourceModel = new TranslateRemoteModel.Builder(mlSource).build();
        TranslateRemoteModel targetModel = new TranslateRemoteModel.Builder(mlTarget).build();
        Tasks.<Boolean>whenAllSuccess(
                        remoteModelManager.isModelDownloaded(sourceModel),
                        remoteModelManager.isModelDownloaded(targetModel))
                .addOnSuccessListener(results -> {
                    boolean srcOk = results.size() > 0 && Boolean.TRUE.equals(results.get(0));
                    boolean tgtOk = results.size() > 1 && Boolean.TRUE.equals(results.get(1));
                    boolean bothReady = srcOk && tgtOk;
                    String label = bothReady
                            ? "Offline Ready (Both Models Installed)"
                            : "Download Needed for Offline Use";
                    callback.onResult(bothReady, true, label);
                })
                .addOnFailureListener(e ->
                        callback.onResult(false, true, "Offline status unavailable"));
    }

    private void updatePackStatus(String code, String name, String status) {
        executorService.execute(() ->
                packDao.upsert(new LanguagePackEntity(code, name, status, System.currentTimeMillis())));
    }

    private void postSuccess(ModelActionCallback callback, String msg) {
        if (callback != null) {
            mainHandler.post(() -> callback.onSuccess(msg));
        }
    }

    private void postError(ModelActionCallback callback, String msg) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(msg));
        }
    }
}
