package com.example.bridge.cloud;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.firestore.FirebaseFirestoreException;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.CancellationException;

/**
 * Structured JSON logger and user-friendly message mapper for every Firestore error.
 */
public final class FirestoreErrorHandler {

    private static final String TAG = "FirestoreError";

    public enum OperationType {
        CREATE("create"),
        UPDATE("update"),
        DELETE("delete"),
        LIST("list"),
        GET("get"),
        WRITE("write");

        private final String value;

        OperationType(String value) {
            this.value = value;
        }

        public String getValue() {
            return value;
        }
    }

    private FirestoreErrorHandler() {
    }

    @NonNull
    public static String handleFirestoreError(
            @NonNull Throwable exception,
            @NonNull OperationType operationType,
            @Nullable String path) {
        Throwable rootError = findRootFirestoreError(exception);
        FirebaseUser currentUser = safeGetCurrentUser();

        JSONArray providerInfoArray = new JSONArray();
        if (currentUser != null) {
            for (UserInfo provider : currentUser.getProviderData()) {
                JSONObject providerJson = new JSONObject();
                try {
                    providerJson.put("providerId", provider.getProviderId());
                    providerJson.put("email", provider.getEmail() != null ? provider.getEmail() : JSONObject.NULL);
                    providerInfoArray.put(providerJson);
                } catch (JSONException ignored) {
                }
            }
        }

        JSONObject authInfoJson = new JSONObject();
        try {
            if (currentUser != null) {
                authInfoJson.put("userId", currentUser.getUid());
                authInfoJson.put("email", currentUser.getEmail() != null ? currentUser.getEmail() : JSONObject.NULL);
                authInfoJson.put("emailVerified", currentUser.isEmailVerified());
                authInfoJson.put("tenantId", currentUser.getTenantId() != null ? currentUser.getTenantId() : JSONObject.NULL);
            } else {
                authInfoJson.put("userId", JSONObject.NULL);
                authInfoJson.put("email", JSONObject.NULL);
                authInfoJson.put("emailVerified", JSONObject.NULL);
                authInfoJson.put("tenantId", JSONObject.NULL);
            }
            authInfoJson.put("providerInfo", providerInfoArray);
        } catch (JSONException ignored) {
        }

        JSONObject errorInfoJson = new JSONObject();
        try {
            String message = rootError.getMessage();
            errorInfoJson.put("error", message != null ? message : rootError.toString());
            errorInfoJson.put("operationType", operationType.getValue());
            errorInfoJson.put("path", path != null ? path : JSONObject.NULL);
            errorInfoJson.put("authInfo", authInfoJson);
        } catch (JSONException ignored) {
        }

        String jsonString = errorInfoJson.toString();
        Log.e(TAG, "Firestore Error: " + jsonString);
        return jsonString;
    }

    @NonNull
    public static String toFriendlyMessage(@Nullable Throwable exception) {
        if (exception == null) {
            return "Cloud sync failed. Local data remains safe on your device.";
        }
        Throwable root = findRootFirestoreError(exception);
        String msg = root.getMessage();
        if (msg != null && msg.contains("Quota exceeded")) {
            return "Daily cloud database quota exceeded. Your local translations remain safe; cloud sync will resume tomorrow.";
        }
        if (root instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException ffe = (FirebaseFirestoreException) root;
            switch (ffe.getCode()) {
                case PERMISSION_DENIED:
                    return "Cloud permission denied. Please sign in again with Google to verify your session.";
                case UNAVAILABLE:
                    return "Cloud service temporarily unavailable. Offline translations remain available locally.";
                case DEADLINE_EXCEEDED:
                    return "Cloud sync timed out. Check your connection and try again.";
                case UNAUTHENTICATED:
                    return "Please sign in with Google before syncing to the cloud.";
                default:
                    break;
            }
        }
        return msg != null && !msg.trim().isEmpty()
                ? msg
                : "Cloud sync failed. Your local data remains safe on your device.";
    }

    @NonNull
    private static Throwable findRootFirestoreError(@NonNull Throwable exception) {
        Throwable cursor = exception;
        Throwable firstNonCancel = null;
        int depth = 0;
        while (cursor != null && depth < 12) {
            if (cursor instanceof FirebaseFirestoreException) {
                return cursor;
            }
            if (firstNonCancel == null && !(cursor instanceof CancellationException)) {
                firstNonCancel = cursor;
            }
            cursor = cursor.getCause();
            depth++;
        }
        return firstNonCancel != null ? firstNonCancel : exception;
    }

    @Nullable
    private static FirebaseUser safeGetCurrentUser() {
        try {
            return FirebaseAuth.getInstance().getCurrentUser();
        } catch (Exception e) {
            return null;
        }
    }
}
