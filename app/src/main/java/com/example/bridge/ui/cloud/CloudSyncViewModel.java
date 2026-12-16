package com.example.bridge.ui.cloud;

import android.app.Application;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.bridge.cloud.CloudSyncRepository;
import com.example.bridge.cloud.GoogleAuthManager;
import com.example.bridge.cloud.model.UserSyncProfile;
import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.preferences.BridgePreferences;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.Executors;

/**
 * Shared ViewModel managing Google Sign-In state, real-time Firestore listener lifecycle,
 * and manual/automatic Room <-> Cloud Firestore synchronization.
 */
public class CloudSyncViewModel extends AndroidViewModel {

    public static final class UiState {
        public final boolean signedIn;
        public final String uid;
        public final String displayName;
        public final String email;
        public final boolean authLoading;
        public final boolean syncing;
        public final boolean autoSyncEnabled;
        public final int cloudTranslations;
        public final int cloudConversations;
        public final int localTranslations;
        public final String lastSyncLabel;
        public final String statusMessage;
        public final String errorMessage;

        public UiState(
                boolean signedIn,
                String uid,
                String displayName,
                String email,
                boolean authLoading,
                boolean syncing,
                boolean autoSyncEnabled,
                int cloudTranslations,
                int cloudConversations,
                int localTranslations,
                String lastSyncLabel,
                String statusMessage,
                String errorMessage) {
            this.signedIn = signedIn;
            this.uid = uid;
            this.displayName = displayName;
            this.email = email;
            this.authLoading = authLoading;
            this.syncing = syncing;
            this.autoSyncEnabled = autoSyncEnabled;
            this.cloudTranslations = cloudTranslations;
            this.cloudConversations = cloudConversations;
            this.localTranslations = localTranslations;
            this.lastSyncLabel = lastSyncLabel;
            this.statusMessage = statusMessage;
            this.errorMessage = errorMessage;
        }
    }

    private final FirebaseAuth firebaseAuth;
    private final CloudSyncRepository cloudRepository;
    private final BridgePreferences preferences;
    private final MutableLiveData<UiState> uiState = new MutableLiveData<>();

    private boolean signedIn = false;
    private String uid = "";
    private String displayName = "";
    private String email = "";
    private boolean authLoading = false;
    private boolean syncing = false;
    private int cloudTranslations = 0;
    private int cloudConversations = 0;
    private int localTranslations = 0;
    private String statusMessage = "";
    private String errorMessage = null;

    private final FirebaseAuth.AuthStateListener authStateListener;

    public CloudSyncViewModel(@NonNull Application application) {
        super(application);
        this.firebaseAuth = FirebaseAuth.getInstance();
        this.cloudRepository = new CloudSyncRepository(application);
        this.preferences = new BridgePreferences(application);
        this.authStateListener = auth -> {
            FirebaseUser user = auth.getCurrentUser();
            if (user != null && !user.getUid().trim().isEmpty()) {
                signedIn = true;
                uid = user.getUid();
                displayName = user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()
                        ? user.getDisplayName().trim()
                        : "Google Account";
                email = user.getEmail() != null ? user.getEmail() : "";
                startListenersIfEnabled();
            } else {
                signedIn = false;
                uid = "";
                displayName = "";
                email = "";
                cloudTranslations = 0;
                cloudConversations = 0;
                cloudRepository.stopRealtimeListeners();
            }
            refreshLocalCount();
            publishState();
        };
        this.firebaseAuth.addAuthStateListener(authStateListener);
        refreshLocalCount();
        publishState();
    }

    public LiveData<UiState> getUiState() {
        return uiState;
    }

    public void refreshLocalCount() {
        Executors.newSingleThreadExecutor().execute(() -> {
            int count = BridgeDatabase.getInstance(getApplication())
                    .translationHistoryDao()
                    .getCountSync();
            localTranslations = count;
            uiState.postValue(buildState());
        });
    }

    public void signInWithGoogle(@NonNull Context context) {
        if (authLoading) {
            return;
        }
        authLoading = true;
        errorMessage = null;
        statusMessage = "Connecting with Google…";
        publishState();

        GoogleAuthManager.signInWithGoogle(context, new GoogleAuthManager.AuthCallback() {
            @Override
            public void onSuccess(@NonNull FirebaseUser user) {
                authLoading = false;
                errorMessage = null;
                statusMessage = "Signed in. Syncing cloud backup…";
                publishState();
                syncNow();
            }

            @Override
            public void onCancelled() {
                authLoading = false;
                statusMessage = "";
                publishState();
            }

            @Override
            public void onError(@NonNull String message) {
                authLoading = false;
                statusMessage = "";
                errorMessage = message;
                publishState();
            }
        });
    }

    public void syncNow() {
        if (!GoogleAuthManager.isSignedIn()) {
            errorMessage = "Sign in with Google first to sync to the cloud.";
            publishState();
            return;
        }
        if (syncing) {
            return;
        }
        syncing = true;
        errorMessage = null;
        statusMessage = "Syncing translations, favorites & conversations…";
        publishState();

        cloudRepository.syncAllNow(new CloudSyncRepository.SyncCallback() {
            @Override
            public void onComplete(@NonNull CloudSyncRepository.SyncSummary summary) {
                syncing = false;
                cloudTranslations = summary.getCloudTranslationCount();
                cloudConversations = summary.getCloudConversationCount();
                errorMessage = null;
                statusMessage = "Cloud backup up to date (" + summary.getUploadedTranslations()
                        + " uploaded, " + summary.getDownloadedTranslations() + " restored).";
                refreshLocalCount();
                publishState();
            }

            @Override
            public void onError(@NonNull String message) {
                syncing = false;
                statusMessage = "";
                errorMessage = message;
                publishState();
            }
        });
    }

    public void setAutoSyncEnabled(boolean enabled) {
        preferences.setAutoCloudSyncEnabled(enabled);
        if (enabled) {
            startListenersIfEnabled();
            cloudRepository.syncPreferencesIfSignedIn();
        } else {
            cloudRepository.stopRealtimeListeners();
            cloudRepository.syncPreferencesIfSignedIn();
        }
        publishState();
    }

    public void signOut(@NonNull Context context) {
        authLoading = true;
        errorMessage = null;
        statusMessage = "Signing out…";
        publishState();

        GoogleAuthManager.signOut(
                context,
                cloudRepository::stopRealtimeListeners,
                () -> {
                    authLoading = false;
                    statusMessage = "Signed out. Local offline translations remain on this device.";
                    publishState();
                }
        );
    }

    public void clearError() {
        errorMessage = null;
        publishState();
    }

    private void startListenersIfEnabled() {
        if (!signedIn || !preferences.isAutoCloudSyncEnabled()) {
            cloudRepository.stopRealtimeListeners();
            return;
        }
        cloudRepository.startRealtimeListeners(new CloudSyncRepository.CloudCountsListener() {
            @Override
            public void onCountsChanged(int translationsCount, int conversationsCount) {
                cloudTranslations = translationsCount;
                cloudConversations = conversationsCount;
                refreshLocalCount();
                uiState.postValue(buildState());
            }

            @Override
            public void onProfileSynced(@NonNull UserSyncProfile profile) {
                uiState.postValue(buildState());
            }

            @Override
            public void onListenerError(@NonNull String message) {
                errorMessage = message;
                uiState.postValue(buildState());
            }
        });
    }

    private void publishState() {
        uiState.postValue(buildState());
    }

    private UiState buildState() {
        long lastMs = preferences.getLastCloudSyncMillis();
        String lastLabel = lastMs > 0
                ? DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(lastMs))
                : "Not synced yet";
        return new UiState(
                signedIn,
                uid,
                displayName,
                email,
                authLoading,
                syncing,
                preferences.isAutoCloudSyncEnabled(),
                cloudTranslations,
                cloudConversations,
                localTranslations,
                lastLabel,
                statusMessage,
                errorMessage
        );
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        firebaseAuth.removeAuthStateListener(authStateListener);
        cloudRepository.stopRealtimeListeners();
    }
}
