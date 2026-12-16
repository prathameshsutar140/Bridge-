package com.example.bridge.cloud;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.R;
import com.example.bridge.cloud.model.CloudConversationMessage;
import com.example.bridge.cloud.model.CloudConversationSession;
import com.example.bridge.cloud.model.CloudTranslationRecord;
import com.example.bridge.cloud.model.UserSyncProfile;
import com.example.bridge.data.local.BridgeDatabase;
import com.example.bridge.data.local.ConversationDao;
import com.example.bridge.data.local.ConversationEntity;
import com.example.bridge.data.local.ConversationMessageEntity;
import com.example.bridge.data.local.TranslationHistoryDao;
import com.example.bridge.data.local.TranslationHistoryEntity;
import com.example.bridge.data.preferences.BridgePreferences;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coordinates authenticated Firestore backup and bidirectional real-time sync with Room.
 * Strictly uses the custom enterprise database ID from R.string.firestore_database_id
 * and enforces Google Sign-In gating on every read, write, and listener.
 */
public class CloudSyncRepository {

    public static final class SyncSummary {
        private final int uploadedTranslations;
        private final int downloadedTranslations;
        private final int uploadedConversations;
        private final int downloadedConversations;
        private final int cloudTranslationCount;
        private final int cloudConversationCount;
        private final long completedAtMillis;

        public SyncSummary(
                int uploadedTranslations,
                int downloadedTranslations,
                int uploadedConversations,
                int downloadedConversations,
                int cloudTranslationCount,
                int cloudConversationCount,
                long completedAtMillis) {
            this.uploadedTranslations = uploadedTranslations;
            this.downloadedTranslations = downloadedTranslations;
            this.uploadedConversations = uploadedConversations;
            this.downloadedConversations = downloadedConversations;
            this.cloudTranslationCount = cloudTranslationCount;
            this.cloudConversationCount = cloudConversationCount;
            this.completedAtMillis = completedAtMillis;
        }

        public int getUploadedTranslations() {
            return uploadedTranslations;
        }

        public int getDownloadedTranslations() {
            return downloadedTranslations;
        }

        public int getUploadedConversations() {
            return uploadedConversations;
        }

        public int getDownloadedConversations() {
            return downloadedConversations;
        }

        public int getCloudTranslationCount() {
            return cloudTranslationCount;
        }

        public int getCloudConversationCount() {
            return cloudConversationCount;
        }

        public long getCompletedAtMillis() {
            return completedAtMillis;
        }
    }

    public interface SyncCallback {
        void onComplete(@NonNull SyncSummary summary);

        void onError(@NonNull String message);
    }

    public interface CloudCountsListener {
        void onCountsChanged(int cloudTranslations, int cloudConversations);

        void onProfileSynced(@NonNull UserSyncProfile profile);

        void onListenerError(@NonNull String message);
    }

    private final Context appContext;
    private final FirebaseFirestore db;
    private final FirebaseAuth auth;
    private final TranslationHistoryDao historyDao;
    private final ConversationDao conversationDao;
    private final BridgePreferences preferences;
    private final ExecutorService executor;
    private final Handler mainHandler;

    private ListenerRegistration profileListener;
    private ListenerRegistration translationsListener;
    private ListenerRegistration conversationsListener;
    private String listeningUserId;

    public CloudSyncRepository(@NonNull Context context) {
        this(
                context.getApplicationContext(),
                FirebaseFirestore.getInstance(
                        context.getApplicationContext().getString(R.string.firestore_database_id)),
                FirebaseAuth.getInstance()
        );
    }

    public CloudSyncRepository(
            @NonNull Context context,
            @NonNull FirebaseFirestore db,
            @NonNull FirebaseAuth auth) {
        this.appContext = context.getApplicationContext();
        this.db = db;
        this.auth = auth;
        BridgeDatabase database = BridgeDatabase.getInstance(this.appContext);
        this.historyDao = database.translationHistoryDao();
        this.conversationDao = database.conversationDao();
        this.preferences = new BridgePreferences(this.appContext);
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @NonNull
    private String requireUserId() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getUid().trim().isEmpty()) {
            throw new IllegalStateException("User must be signed in with Google before accessing Firestore.");
        }
        return user.getUid();
    }

    private boolean isAuthenticated() {
        FirebaseUser user = auth.getCurrentUser();
        return user != null && !user.getUid().trim().isEmpty();
    }

    private boolean canAutoSync() {
        return isAuthenticated() && preferences.isAutoCloudSyncEnabled();
    }

    /**
     * Attaches real-time snapshot listeners strictly when signed in with a non-blank UID.
     */
    public synchronized void startRealtimeListeners(@Nullable CloudCountsListener listener) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getUid().trim().isEmpty()) {
            stopRealtimeListeners();
            return;
        }
        String uid = user.getUid();
        if (uid.equals(listeningUserId) && translationsListener != null) {
            return;
        }
        stopRealtimeListeners();
        listeningUserId = uid;

        DocumentReference profileRef = db.collection("users").document(uid);
        profileListener = profileRef.addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                if (isSameSignedInUser(uid)) {
                    FirestoreErrorHandler.handleFirestoreError(
                            error, FirestoreErrorHandler.OperationType.GET, profileRef.getPath());
                    if (listener != null) {
                        listener.onListenerError(FirestoreErrorHandler.toFriendlyMessage(error));
                    }
                }
                return;
            }
            if (snapshot != null && snapshot.exists()) {
                UserSyncProfile profile = snapshot.toObject(
                        UserSyncProfile.class, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                if (profile != null) {
                    applyRemotePreferencesIfValid(profile);
                    if (listener != null) {
                        listener.onProfileSynced(profile);
                    }
                }
            }
        });

        CollectionReference translationsRef = db.collection("users").document(uid).collection("translations");
        translationsListener = translationsRef
                .orderBy("clientCreatedAt", Query.Direction.DESCENDING)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        if (isSameSignedInUser(uid)) {
                            FirestoreErrorHandler.handleFirestoreError(
                                    error, FirestoreErrorHandler.OperationType.LIST, translationsRef.getPath());
                            if (listener != null) {
                                listener.onListenerError(FirestoreErrorHandler.toFriendlyMessage(error));
                            }
                        }
                        return;
                    }
                    if (snapshots != null) {
                        List<CloudTranslationRecord> records = snapshots.toObjects(
                                CloudTranslationRecord.class,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                        executor.execute(() -> mergeRemoteTranslationsIntoRoom(records));
                        if (listener != null) {
                            int convCount = lastKnownConversationsCount;
                            lastKnownTranslationsCount = records.size();
                            listener.onCountsChanged(records.size(), convCount);
                        }
                    }
                });

        CollectionReference convsRef = db.collection("users").document(uid).collection("conversations");
        conversationsListener = convsRef
                .orderBy("clientUpdatedAt", Query.Direction.DESCENDING)
                .addSnapshotListener((snapshots, error) -> {
                    if (error != null) {
                        if (isSameSignedInUser(uid)) {
                            FirestoreErrorHandler.handleFirestoreError(
                                    error, FirestoreErrorHandler.OperationType.LIST, convsRef.getPath());
                            if (listener != null) {
                                listener.onListenerError(FirestoreErrorHandler.toFriendlyMessage(error));
                            }
                        }
                        return;
                    }
                    if (snapshots != null) {
                        List<CloudConversationSession> sessions = snapshots.toObjects(
                                CloudConversationSession.class,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                        executor.execute(() -> pullMissingConversationMessages(uid, sessions));
                        if (listener != null) {
                            lastKnownConversationsCount = sessions.size();
                            listener.onCountsChanged(lastKnownTranslationsCount, sessions.size());
                        }
                    }
                });
    }

    private volatile int lastKnownTranslationsCount = 0;
    private volatile int lastKnownConversationsCount = 0;

    public synchronized void stopRealtimeListeners() {
        listeningUserId = null;
        if (profileListener != null) {
            profileListener.remove();
            profileListener = null;
        }
        if (translationsListener != null) {
            translationsListener.remove();
            translationsListener = null;
        }
        if (conversationsListener != null) {
            conversationsListener.remove();
            conversationsListener = null;
        }
    }

    private boolean isSameSignedInUser(@NonNull String uid) {
        FirebaseUser current = auth.getCurrentUser();
        return current != null && uid.equals(current.getUid());
    }

    /**
     * Full bidirectional sync of user profile/preferences, translations/favorites, and conversations.
     */
    public void syncAllNow(@NonNull SyncCallback callback) {
        executor.execute(() -> {
            String currentPath = "users";
            FirestoreErrorHandler.OperationType currentOp = FirestoreErrorHandler.OperationType.WRITE;
            try {
                String uid = requireUserId();
                FirebaseUser user = auth.getCurrentUser();

                // 1. Upsert user sync profile & preferences
                currentPath = "users/" + uid;
                upsertUserProfileSync(uid, user);

                // 2. Push & pull translations
                currentPath = "users/" + uid + "/translations";
                currentOp = FirestoreErrorHandler.OperationType.LIST;
                QuerySnapshot remoteTranslationsSnap = Tasks.await(
                        db.collection("users").document(uid)
                                .collection("translations")
                                .orderBy("clientCreatedAt", Query.Direction.DESCENDING)
                                .get()
                );
                List<CloudTranslationRecord> remoteRecords = remoteTranslationsSnap.toObjects(
                        CloudTranslationRecord.class, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                Map<String, CloudTranslationRecord> remoteById = new HashMap<>();
                for (CloudTranslationRecord rec : remoteRecords) {
                    if (rec.getId() != null && !rec.getId().isEmpty()) {
                        remoteById.put(rec.getId(), rec);
                    }
                }

                List<TranslationHistoryEntity> localRecords = historyDao.getAllHistorySync();
                int uploadedTranslations = 0;
                for (TranslationHistoryEntity local : localRecords) {
                    String docId = buildTranslationDocId(local);
                    if (docId == null) {
                        continue;
                    }
                    CloudTranslationRecord existingRemote = remoteById.get(docId);
                    DocumentReference docRef = db.collection("users").document(uid)
                            .collection("translations").document(docId);
                    currentPath = docRef.getPath();
                    if (existingRemote == null) {
                        currentOp = FirestoreErrorHandler.OperationType.CREATE;
                        Tasks.await(docRef.set(buildTranslationCreateMap(uid, local)));
                        uploadedTranslations++;
                    } else if (existingRemote.isFavorite() != local.isFavorite()) {
                        currentOp = FirestoreErrorHandler.OperationType.UPDATE;
                        Map<String, Object> patch = new HashMap<>();
                        patch.put("favorite", local.isFavorite());
                        patch.put("updatedAt", FieldValue.serverTimestamp());
                        Tasks.await(docRef.update(patch));
                        uploadedTranslations++;
                    }
                }

                int downloadedTranslations = mergeRemoteTranslationsIntoRoom(remoteRecords);

                // 3. Push & pull conversations + child messages
                currentPath = "users/" + uid + "/conversations";
                currentOp = FirestoreErrorHandler.OperationType.LIST;
                QuerySnapshot remoteConvSnap = Tasks.await(
                        db.collection("users").document(uid)
                                .collection("conversations")
                                .orderBy("clientUpdatedAt", Query.Direction.DESCENDING)
                                .get()
                );
                List<CloudConversationSession> remoteSessions = remoteConvSnap.toObjects(
                        CloudConversationSession.class, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                Map<String, CloudConversationSession> remoteConvMap = new HashMap<>();
                for (CloudConversationSession s : remoteSessions) {
                    if (s.getId() != null && !s.getId().isEmpty()) {
                        remoteConvMap.put(s.getId(), s);
                    }
                }

                List<ConversationEntity> localConvs = conversationDao.getAllConversationsSync();
                int uploadedConvs = 0;
                for (ConversationEntity localConv : localConvs) {
                    String convDocId = buildConversationDocId(localConv);
                    if (convDocId == null) {
                        continue;
                    }
                    List<ConversationMessageEntity> localMsgs =
                            conversationDao.getMessagesForConversationSync(localConv.getId());
                    DocumentReference convRef = db.collection("users").document(uid)
                            .collection("conversations").document(convDocId);
                    currentPath = convRef.getPath();
                    CloudConversationSession existingConv = remoteConvMap.get(convDocId);
                    if (existingConv == null) {
                        currentOp = FirestoreErrorHandler.OperationType.CREATE;
                        Tasks.await(convRef.set(buildConversationCreateMap(uid, localConv, localMsgs.size())));
                        uploadedConvs++;
                    } else if (existingConv.getMessageCount() != localMsgs.size()
                            || existingConv.getClientUpdatedAt() < localConv.getUpdatedAt()) {
                        currentOp = FirestoreErrorHandler.OperationType.UPDATE;
                        Tasks.await(convRef.update(buildConversationUpdateMap(localConv, localMsgs.size())));
                    }

                    // Push missing messages after parent exists
                    QuerySnapshot existingMsgSnap = Tasks.await(
                            convRef.collection("messages")
                                    .orderBy("clientCreatedAt", Query.Direction.ASCENDING)
                                    .get()
                    );
                    Map<String, CloudConversationMessage> existingMsgsById = new HashMap<>();
                    for (CloudConversationMessage m : existingMsgSnap.toObjects(
                            CloudConversationMessage.class, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)) {
                        existingMsgsById.put(m.getId(), m);
                    }
                    for (ConversationMessageEntity localMsg : localMsgs) {
                        String msgDocId = buildMessageDocId(localMsg);
                        if (msgDocId == null) {
                            continue;
                        }
                        if (!existingMsgsById.containsKey(msgDocId)) {
                            DocumentReference msgRef = convRef.collection("messages").document(msgDocId);
                            currentPath = msgRef.getPath();
                            currentOp = FirestoreErrorHandler.OperationType.CREATE;
                            Tasks.await(msgRef.set(buildMessageCreateMap(uid, convDocId, localMsg)));
                        }
                    }
                }

                int downloadedConvs = pullMissingConversationMessages(uid, remoteSessions);

                int finalCloudTranslations = Math.max(remoteRecords.size(), localRecords.size());
                int finalCloudConvs = Math.max(remoteSessions.size(), localConvs.size());
                long now = System.currentTimeMillis();
                String summaryText = "Synced " + finalCloudTranslations + " translations • "
                        + finalCloudConvs + " conversations";
                preferences.setLastCloudSyncMillis(now);
                preferences.setLastCloudSyncStatus(summaryText);

                SyncSummary summary = new SyncSummary(
                        uploadedTranslations,
                        downloadedTranslations,
                        uploadedConvs,
                        downloadedConvs,
                        finalCloudTranslations,
                        finalCloudConvs,
                        now
                );
                mainHandler.post(() -> callback.onComplete(summary));
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, currentOp, currentPath);
                String msg = FirestoreErrorHandler.toFriendlyMessage(e);
                preferences.setLastCloudSyncStatus("Sync error: " + msg);
                mainHandler.post(() -> callback.onError(msg));
            }
        });
    }

    public void syncPreferencesIfSignedIn() {
        if (!canAutoSync()) {
            return;
        }
        executor.execute(() -> {
            String path = "users";
            try {
                String uid = requireUserId();
                path = "users/" + uid;
                upsertUserProfileSync(uid, auth.getCurrentUser());
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, FirestoreErrorHandler.OperationType.WRITE, path);
            }
        });
    }

    public void syncTranslationUpsertIfSignedIn(@NonNull TranslationHistoryEntity entity) {
        if (!canAutoSync()) {
            return;
        }
        executor.execute(() -> {
            String docPath = "users";
            FirestoreErrorHandler.OperationType op = FirestoreErrorHandler.OperationType.WRITE;
            try {
                String uid = requireUserId();
                String docId = buildTranslationDocId(entity);
                if (docId == null) {
                    return;
                }
                DocumentReference ref = db.collection("users").document(uid)
                        .collection("translations").document(docId);
                docPath = ref.getPath();
                DocumentSnapshot snap = Tasks.await(ref.get());
                if (!snap.exists()) {
                    op = FirestoreErrorHandler.OperationType.CREATE;
                    Tasks.await(ref.set(buildTranslationCreateMap(uid, entity)));
                } else {
                    op = FirestoreErrorHandler.OperationType.UPDATE;
                    Map<String, Object> patch = new HashMap<>();
                    patch.put("favorite", entity.isFavorite());
                    patch.put("updatedAt", FieldValue.serverTimestamp());
                    Tasks.await(ref.update(patch));
                }
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, op, docPath);
            }
        });
    }

    public void syncTranslationFavoriteIfSignedIn(@Nullable TranslationHistoryEntity entity, boolean isFavorite) {
        if (!canAutoSync() || entity == null) {
            return;
        }
        executor.execute(() -> {
            String docPath = "users";
            FirestoreErrorHandler.OperationType op = FirestoreErrorHandler.OperationType.UPDATE;
            try {
                String uid = requireUserId();
                String docId = buildTranslationDocId(entity);
                if (docId == null) {
                    return;
                }
                DocumentReference ref = db.collection("users").document(uid)
                        .collection("translations").document(docId);
                docPath = ref.getPath();
                DocumentSnapshot snap = Tasks.await(ref.get());
                if (snap.exists()) {
                    Map<String, Object> patch = new HashMap<>();
                    patch.put("favorite", isFavorite);
                    patch.put("updatedAt", FieldValue.serverTimestamp());
                    Tasks.await(ref.update(patch));
                } else {
                    op = FirestoreErrorHandler.OperationType.CREATE;
                    entity.setFavorite(isFavorite);
                    Tasks.await(ref.set(buildTranslationCreateMap(uid, entity)));
                }
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, op, docPath);
            }
        });
    }

    public void syncTranslationDeleteIfSignedIn(@Nullable TranslationHistoryEntity entity) {
        if (!canAutoSync() || entity == null) {
            return;
        }
        executor.execute(() -> {
            String docPath = "users";
            try {
                String uid = requireUserId();
                String docId = buildTranslationDocId(entity);
                if (docId == null) {
                    return;
                }
                DocumentReference ref = db.collection("users").document(uid)
                        .collection("translations").document(docId);
                docPath = ref.getPath();
                Tasks.await(ref.delete());
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, FirestoreErrorHandler.OperationType.DELETE, docPath);
            }
        });
    }

    public void syncConversationSessionIfSignedIn(
            @Nullable ConversationEntity conversation,
            @Nullable List<ConversationMessageEntity> messages) {
        if (!canAutoSync() || conversation == null) {
            return;
        }
        executor.execute(() -> {
            String docPath = "users";
            FirestoreErrorHandler.OperationType op = FirestoreErrorHandler.OperationType.WRITE;
            try {
                String uid = requireUserId();
                String convDocId = buildConversationDocId(conversation);
                if (convDocId == null) {
                    return;
                }
                DocumentReference convRef = db.collection("users").document(uid)
                        .collection("conversations").document(convDocId);
                docPath = convRef.getPath();
                int count = messages != null ? messages.size() : 0;
                DocumentSnapshot snap = Tasks.await(convRef.get());
                if (!snap.exists()) {
                    op = FirestoreErrorHandler.OperationType.CREATE;
                    Tasks.await(convRef.set(buildConversationCreateMap(uid, conversation, count)));
                } else {
                    op = FirestoreErrorHandler.OperationType.UPDATE;
                    Tasks.await(convRef.update(buildConversationUpdateMap(conversation, count)));
                }
                if (messages != null) {
                    for (ConversationMessageEntity msg : messages) {
                        String msgId = buildMessageDocId(msg);
                        if (msgId == null) {
                            continue;
                        }
                        DocumentReference msgRef = convRef.collection("messages").document(msgId);
                        docPath = msgRef.getPath();
                        DocumentSnapshot msgSnap = Tasks.await(msgRef.get());
                        if (!msgSnap.exists()) {
                            op = FirestoreErrorHandler.OperationType.CREATE;
                            Tasks.await(msgRef.set(buildMessageCreateMap(uid, convDocId, msg)));
                        } else {
                            op = FirestoreErrorHandler.OperationType.UPDATE;
                            Tasks.await(msgRef.update(buildMessageUpdateMap(msg)));
                        }
                    }
                }
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, op, docPath);
            }
        });
    }

    public void syncConversationDeleteIfSignedIn(@Nullable ConversationEntity conversation) {
        if (!canAutoSync() || conversation == null) {
            return;
        }
        executor.execute(() -> {
            String docPath = "users";
            try {
                String uid = requireUserId();
                String convDocId = buildConversationDocId(conversation);
                if (convDocId == null) {
                    return;
                }
                DocumentReference convRef = db.collection("users").document(uid)
                        .collection("conversations").document(convDocId);
                docPath = convRef.getPath();
                QuerySnapshot msgs = Tasks.await(convRef.collection("messages").get());
                List<Task<Void>> deletes = new ArrayList<>();
                for (DocumentSnapshot d : msgs.getDocuments()) {
                    deletes.add(d.getReference().delete());
                }
                if (!deletes.isEmpty()) {
                    Tasks.await(Tasks.whenAll(deletes));
                }
                Tasks.await(convRef.delete());
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(e, FirestoreErrorHandler.OperationType.DELETE, docPath);
            }
        });
    }

    private void upsertUserProfileSync(@NonNull String uid, @Nullable FirebaseUser user) throws Exception {
        DocumentReference profileRef = db.collection("users").document(uid);
        DocumentSnapshot existing = Tasks.await(profileRef.get());

        String displayName = user != null && user.getDisplayName() != null && !user.getDisplayName().trim().isEmpty()
                ? clamp(user.getDisplayName().trim(), 120)
                : "BRIDGE User";
        String email = user != null && user.getEmail() != null && !user.getEmail().trim().isEmpty()
                ? clamp(user.getEmail().trim(), 254)
                : null;
        String srcLang = clampLang(preferences.getSourceLanguageCode(), "en");
        String tgtLang = clampLang(preferences.getTargetLanguageCode(), "hi");
        int theme = Math.max(0, Math.min(2, preferences.getThemeMode()));
        double fontScale = Math.max(0.85, Math.min(1.5, preferences.getFontScale()));
        boolean autoSync = preferences.isAutoCloudSyncEnabled();

        Map<String, Object> payload = new HashMap<>();
        payload.put("displayName", displayName);
        if (email != null) {
            payload.put("email", email);
        }
        payload.put("sourceLanguage", srcLang);
        payload.put("targetLanguage", tgtLang);
        payload.put("themeMode", theme);
        payload.put("fontScale", fontScale);
        payload.put("autoSyncEnabled", autoSync);
        payload.put("updatedAt", FieldValue.serverTimestamp());

        if (!existing.exists()) {
            payload.put("userId", uid);
            payload.put("createdAt", FieldValue.serverTimestamp());
            Tasks.await(profileRef.set(payload));
        } else {
            Tasks.await(profileRef.update(payload));
        }
    }

    private int mergeRemoteTranslationsIntoRoom(@NonNull List<CloudTranslationRecord> remoteRecords) {
        int inserted = 0;
        for (CloudTranslationRecord remote : remoteRecords) {
            if (remote.getSourceText() == null || remote.getTranslatedText() == null) {
                continue;
            }
            TranslationHistoryEntity existing = historyDao.findMatchingSync(
                    remote.getClientCreatedAt(),
                    remote.getSourceLanguage(),
                    remote.getTargetLanguage(),
                    remote.getSourceText());
            if (existing == null) {
                TranslationHistoryEntity entity = new TranslationHistoryEntity(
                        remote.getSourceText(),
                        remote.getTranslatedText(),
                        remote.getSourceLanguage(),
                        remote.getTargetLanguage(),
                        remote.getTranslationEngine(),
                        remote.getClientCreatedAt(),
                        remote.isFavorite()
                );
                historyDao.insert(entity);
                inserted++;
            } else if (existing.isFavorite() != remote.isFavorite()) {
                historyDao.updateFavorite(existing.getId(), remote.isFavorite());
            }
        }
        return inserted;
    }

    private int pullMissingConversationMessages(
            @NonNull String uid,
            @NonNull List<CloudConversationSession> remoteSessions) {
        int downloadedConvs = 0;
        for (CloudConversationSession session : remoteSessions) {
            if (session.getId() == null || session.getId().isEmpty()) {
                continue;
            }
            ConversationEntity localConv = conversationDao.findMatchingConversationSync(
                    session.getClientCreatedAt(),
                    session.getSpeakerALang(),
                    session.getSpeakerBLang());
            long localConvId;
            if (localConv == null) {
                ConversationEntity newEntity = new ConversationEntity(
                        session.getSpeakerALang(),
                        session.getSpeakerBLang(),
                        session.getTitle(),
                        session.getClientCreatedAt(),
                        session.getClientUpdatedAt()
                );
                localConvId = conversationDao.insertConversation(newEntity);
                downloadedConvs++;
            } else {
                localConvId = localConv.getId();
            }

            CollectionReference msgRef = db.collection("users").document(uid)
                    .collection("conversations").document(session.getId())
                    .collection("messages");
            try {
                QuerySnapshot msgSnap = Tasks.await(
                        msgRef.orderBy("clientCreatedAt", Query.Direction.ASCENDING).get());
                List<CloudConversationMessage> remoteMsgs = msgSnap.toObjects(
                        CloudConversationMessage.class,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                for (CloudConversationMessage rm : remoteMsgs) {
                    ConversationMessageEntity existingMsg = conversationDao.findMatchingMessageSync(
                            localConvId,
                            rm.getClientCreatedAt(),
                            rm.getSpeakerRole(),
                            rm.getOriginalText());
                    if (existingMsg == null) {
                        conversationDao.insertMessage(new ConversationMessageEntity(
                                localConvId,
                                rm.getSpeakerRole(),
                                rm.getSourceLanguage(),
                                rm.getTargetLanguage(),
                                rm.getOriginalText(),
                                rm.getTranslatedText(),
                                rm.getEngineUsed(),
                                rm.getClientCreatedAt()
                        ));
                    }
                }
            } catch (Exception e) {
                FirestoreErrorHandler.handleFirestoreError(
                        e, FirestoreErrorHandler.OperationType.LIST, msgRef.getPath());
            }
        }
        return downloadedConvs;
    }

    private void applyRemotePreferencesIfValid(@NonNull UserSyncProfile profile) {
        if (profile.getSourceLanguage() != null && profile.getSourceLanguage().length() >= 2) {
            preferences.setSourceLanguageCode(profile.getSourceLanguage());
        }
        if (profile.getTargetLanguage() != null && profile.getTargetLanguage().length() >= 2) {
            preferences.setTargetLanguageCode(profile.getTargetLanguage());
        }
    }

    @NonNull
    private static Map<String, Object> buildTranslationCreateMap(
            @NonNull String uid,
            @NonNull TranslationHistoryEntity entity) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", uid);
        map.put("sourceText", clampNonEmpty(entity.getSourceText(), 5000, "-"));
        map.put("translatedText", clampNonEmpty(entity.getTranslatedText(), 5000, "-"));
        map.put("sourceLanguage", clampLang(entity.getSourceLanguage(), "en"));
        map.put("targetLanguage", clampLang(entity.getTargetLanguage(), "hi"));
        map.put("translationEngine", clampNonEmpty(entity.getTranslationEngine(), 64, "Offline ML Kit"));
        map.put("favorite", entity.isFavorite());
        map.put("clientCreatedAt", Math.max(0L, entity.getCreatedAt()));
        map.put("createdAt", FieldValue.serverTimestamp());
        map.put("updatedAt", FieldValue.serverTimestamp());
        return map;
    }

    @NonNull
    private static Map<String, Object> buildConversationCreateMap(
            @NonNull String uid,
            @NonNull ConversationEntity entity,
            int messageCount) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", uid);
        map.put("speakerALang", clampLang(entity.getSpeakerALang(), "en"));
        map.put("speakerBLang", clampLang(entity.getSpeakerBLang(), "hi"));
        map.put("title", clampNonEmpty(entity.getTitle(), 160, "BRIDGE Conversation"));
        map.put("clientCreatedAt", Math.max(0L, entity.getCreatedAt()));
        map.put("clientUpdatedAt", Math.max(0L, entity.getUpdatedAt()));
        map.put("messageCount", Math.max(0, Math.min(5000, messageCount)));
        map.put("createdAt", FieldValue.serverTimestamp());
        map.put("updatedAt", FieldValue.serverTimestamp());
        return map;
    }

    @NonNull
    private static Map<String, Object> buildConversationUpdateMap(
            @NonNull ConversationEntity entity,
            int messageCount) {
        Map<String, Object> map = new HashMap<>();
        map.put("speakerALang", clampLang(entity.getSpeakerALang(), "en"));
        map.put("speakerBLang", clampLang(entity.getSpeakerBLang(), "hi"));
        map.put("title", clampNonEmpty(entity.getTitle(), 160, "BRIDGE Conversation"));
        map.put("clientUpdatedAt", Math.max(0L, entity.getUpdatedAt()));
        map.put("messageCount", Math.max(0, Math.min(5000, messageCount)));
        map.put("updatedAt", FieldValue.serverTimestamp());
        return map;
    }

    @NonNull
    private static Map<String, Object> buildMessageCreateMap(
            @NonNull String uid,
            @NonNull String convDocId,
            @NonNull ConversationMessageEntity msg) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", uid);
        map.put("conversationId", convDocId);
        map.put("speakerRole", msg.getSpeakerRole() == 2 ? 2 : 1);
        map.put("sourceLanguage", clampLang(msg.getSourceLanguage(), "en"));
        map.put("targetLanguage", clampLang(msg.getTargetLanguage(), "hi"));
        map.put("originalText", clampNonEmpty(msg.getOriginalText(), 3000, "-"));
        map.put("translatedText", clampNonEmpty(msg.getTranslatedText(), 3000, "-"));
        map.put("engineUsed", clampNonEmpty(msg.getEngineUsed(), 64, "Offline ML Kit"));
        map.put("clientCreatedAt", Math.max(0L, msg.getCreatedAt()));
        map.put("createdAt", FieldValue.serverTimestamp());
        map.put("updatedAt", FieldValue.serverTimestamp());
        return map;
    }

    @NonNull
    private static Map<String, Object> buildMessageUpdateMap(@NonNull ConversationMessageEntity msg) {
        Map<String, Object> map = new HashMap<>();
        map.put("originalText", clampNonEmpty(msg.getOriginalText(), 3000, "-"));
        map.put("translatedText", clampNonEmpty(msg.getTranslatedText(), 3000, "-"));
        map.put("engineUsed", clampNonEmpty(msg.getEngineUsed(), 64, "Offline ML Kit"));
        map.put("updatedAt", FieldValue.serverTimestamp());
        return map;
    }

    @Nullable
    public static String buildTranslationDocId(@Nullable TranslationHistoryEntity entity) {
        if (entity == null || entity.getSourceText() == null || entity.getSourceText().trim().isEmpty()) {
            return null;
        }
        String raw = Math.max(0L, entity.getCreatedAt())
                + "|" + safeStr(entity.getSourceLanguage())
                + "|" + safeStr(entity.getTargetLanguage())
                + "|" + safeStr(entity.getSourceText());
        return "tr_" + sha256Prefix(raw, 28);
    }

    @Nullable
    public static String buildConversationDocId(@Nullable ConversationEntity entity) {
        if (entity == null) {
            return null;
        }
        String raw = Math.max(0L, entity.getCreatedAt())
                + "|" + safeStr(entity.getSpeakerALang())
                + "|" + safeStr(entity.getSpeakerBLang());
        return "conv_" + sha256Prefix(raw, 28);
    }

    @Nullable
    public static String buildMessageDocId(@Nullable ConversationMessageEntity msg) {
        if (msg == null || msg.getOriginalText().trim().isEmpty()) {
            return null;
        }
        String raw = Math.max(0L, msg.getCreatedAt())
                + "|" + msg.getSpeakerRole()
                + "|" + safeStr(msg.getOriginalText());
        return "msg_" + sha256Prefix(raw, 28);
    }

    @NonNull
    private static String sha256Prefix(@NonNull String input, int maxChars) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.length() > maxChars ? sb.substring(0, maxChars) : sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(Math.abs(input.hashCode()));
        }
    }

    @NonNull
    private static String clamp(@NonNull String value, int maxLen) {
        return value.length() > maxLen ? value.substring(0, maxLen) : value;
    }

    @NonNull
    private static String clampNonEmpty(@Nullable String value, int maxLen, @NonNull String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    @NonNull
    private static String clampLang(@Nullable String code, @NonNull String fallback) {
        if (code == null || code.trim().length() < 2) {
            return fallback;
        }
        String trimmed = code.trim();
        return trimmed.length() > 16 ? trimmed.substring(0, 16) : trimmed;
    }

    @NonNull
    private static String safeStr(@Nullable String s) {
        return s != null ? s : "";
    }
}
