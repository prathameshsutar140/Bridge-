package com.example.bridge.ui.packs;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.data.local.LanguagePackEntity;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.data.repository.ModelManagerRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ViewModel for LanguagePacksFragment managing installed model sync, search/filter chips,
 * Wi-Fi-only preference, and download/delete actions.
 */
public class LanguagePacksViewModel extends AndroidViewModel {

    public enum FilterMode {
        ALL,
        DOWNLOADED,
        AVAILABLE
    }

    private final ModelManagerRepository modelRepository;
    private final BridgePreferences preferences;

    private final MutableLiveData<String> searchQuery = new MutableLiveData<>("");
    private final MutableLiveData<FilterMode> filterMode = new MutableLiveData<>(FilterMode.ALL);
    private final MutableLiveData<String> actionMessage = new MutableLiveData<>();
    private final MediatorLiveData<List<LanguagePackEntity>> filteredPacks = new MediatorLiveData<>();

    private List<LanguagePackEntity> latestRawPacks = new ArrayList<>();

    public LanguagePacksViewModel(@NonNull Application application) {
        super(application);
        this.modelRepository = new ModelManagerRepository(application);
        this.preferences = new BridgePreferences(application);

        LiveData<List<LanguagePackEntity>> sourcePacks = modelRepository.getAllPacks();
        filteredPacks.addSource(sourcePacks, packs -> {
            latestRawPacks = packs != null ? packs : new ArrayList<>();
            recomputeFilter();
        });
        filteredPacks.addSource(searchQuery, q -> recomputeFilter());
        filteredPacks.addSource(filterMode, f -> recomputeFilter());

        modelRepository.refreshModelStatuses();
    }

    public LiveData<List<LanguagePackEntity>> getFilteredPacks() {
        return filteredPacks;
    }

    public LiveData<Integer> getDownloadedCount() {
        return modelRepository.getDownloadedCount();
    }

    public LiveData<String> getActionMessage() {
        return actionMessage;
    }

    public void clearActionMessage() {
        actionMessage.setValue(null);
    }

    public void setSearchQuery(String query) {
        searchQuery.setValue(query != null ? query : "");
    }

    public void setFilterMode(FilterMode mode) {
        filterMode.setValue(mode);
    }

    public boolean isWifiOnlyDownloads() {
        return preferences.isWifiOnlyDownloads();
    }

    public void setWifiOnlyDownloads(boolean wifiOnly) {
        preferences.setWifiOnlyDownloads(wifiOnly);
    }

    public void refreshModels() {
        modelRepository.refreshModelStatuses();
    }

    public void downloadPack(String languageCode) {
        modelRepository.downloadModel(
                languageCode,
                preferences.isWifiOnlyDownloads(),
                new ModelManagerRepository.ModelActionCallback() {
                    @Override
                    public void onSuccess(String message) {
                        actionMessage.setValue(message);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        actionMessage.setValue(errorMessage);
                    }
                });
    }

    public void deletePack(String languageCode) {
        modelRepository.deleteModel(
                languageCode,
                new ModelManagerRepository.ModelActionCallback() {
                    @Override
                    public void onSuccess(String message) {
                        actionMessage.setValue(message);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        actionMessage.setValue(errorMessage);
                    }
                });
    }

    private void recomputeFilter() {
        String q = searchQuery.getValue() != null
                ? searchQuery.getValue().trim().toLowerCase(Locale.ROOT)
                : "";
        FilterMode mode = filterMode.getValue() != null ? filterMode.getValue() : FilterMode.ALL;

        List<LanguagePackEntity> result = new ArrayList<>();
        for (LanguagePackEntity pack : latestRawPacks) {
            boolean matchesFilter;
            if (mode == FilterMode.DOWNLOADED) {
                matchesFilter = pack.isDownloaded();
            } else if (mode == FilterMode.AVAILABLE) {
                matchesFilter = !pack.isDownloaded();
            } else {
                matchesFilter = true;
            }
            if (!matchesFilter) {
                continue;
            }

            if (q.isEmpty()) {
                result.add(pack);
            } else {
                String name = pack.getLanguageName() != null
                        ? pack.getLanguageName().toLowerCase(Locale.ROOT)
                        : "";
                String code = pack.getLanguageCode().toLowerCase(Locale.ROOT);
                if (name.contains(q) || code.contains(q)) {
                    result.add(pack);
                }
            }
        }
        filteredPacks.setValue(result);
    }
}
