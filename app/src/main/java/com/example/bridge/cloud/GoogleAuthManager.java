package com.example.bridge.cloud;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.CancellationSignal;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.example.R;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

/**
 * Manages Google Sign-In exclusively via Jetpack Credential Manager + Firebase Auth.
 * Enforces single-option GetCredentialRequest, recursive Activity context unwrapping,
 * separate GetCredentialCancellationException handling, and listener-safe sign-out.
 */
public final class GoogleAuthManager {

    private static final String TAG = "Auth";

    public interface AuthCallback {
        void onSuccess(@NonNull FirebaseUser user);

        void onCancelled();

        void onError(@NonNull String message);
    }

    private GoogleAuthManager() {
    }

    @Nullable
    public static FirebaseUser getCurrentUser() {
        try {
            return FirebaseAuth.getInstance().getCurrentUser();
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isSignedIn() {
        FirebaseUser user = getCurrentUser();
        return user != null && user.getUid() != null && !user.getUid().trim().isEmpty();
    }

    /**
     * Unwraps ContextWrapper chains (e.g., ContextThemeWrapper inside dialogs/sheets)
     * to find the host Activity required by Credential Manager.
     */
    @Nullable
    public static Activity findActivity(@Nullable Context context) {
        Context current = context;
        int guard = 0;
        while (current instanceof ContextWrapper && guard < 24) {
            if (current instanceof Activity) {
                return (Activity) current;
            }
            current = ((ContextWrapper) current).getBaseContext();
            guard++;
        }
        return current instanceof Activity ? (Activity) current : null;
    }

    /**
     * Silent auto sign-in for previously authorized accounts on startup.
     * Uses a single GetGoogleIdOption per GetCredentialRequest.
     */
    public static void attemptAutoSignIn(
            @NonNull Context context,
            @Nullable AuthCallback callback) {
        FirebaseUser existing = getCurrentUser();
        if (existing != null) {
            if (callback != null) {
                callback.onSuccess(existing);
            }
            return;
        }

        Activity activity = findActivity(context);
        if (activity == null) {
            if (callback != null) {
                callback.onCancelled();
            }
            return;
        }

        String clientId = resolveWebClientId(context);
        if (clientId == null) {
            if (callback != null) {
                callback.onCancelled();
            }
            return;
        }

        CredentialManager credentialManager = CredentialManager.create(context.getApplicationContext());
        GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build();

        credentialManager.getCredentialAsync(
                activity,
                request,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        handleCredentialResponse(response.getCredential(), callback, true);
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (e instanceof NoCredentialException) {
                            Log.d(TAG, "No authorized Google credentials cached for silent sign-in.");
                        }
                        if (callback != null) {
                            callback.onCancelled();
                        }
                    }
                }
        );
    }

    /**
     * Interactive Google Sign-In flow triggered by the visible "Sign in with Google" button.
     * Uses a single GetSignInWithGoogleOption per GetCredentialRequest for API 36 compatibility.
     */
    public static void signInWithGoogle(
            @NonNull Context context,
            @NonNull AuthCallback callback) {
        Activity activity = findActivity(context);
        if (activity == null) {
            callback.onError("Unable to launch Google Sign-In without an Activity context.");
            return;
        }

        String clientId = resolveWebClientId(context);
        if (clientId == null) {
            callback.onError("Google Sign-In configuration missing: default_web_client_id not found.");
            return;
        }

        CredentialManager credentialManager = CredentialManager.create(context.getApplicationContext());
        GetSignInWithGoogleOption signInOption =
                new GetSignInWithGoogleOption.Builder(clientId).build();

        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build();

        credentialManager.getCredentialAsync(
                activity,
                request,
                new CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        handleCredentialResponse(response.getCredential(), callback, false);
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (e instanceof GetCredentialCancellationException) {
                            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: " + e.getMessage(), e);
                            callback.onCancelled();
                        } else if (e instanceof NoCredentialException) {
                            Log.w(TAG, "No Google credentials available on device", e);
                            callback.onError("No Google account found on this device. Add a Google account in device Settings to enable Cloud Sync.");
                        } else {
                            Log.e(TAG, "Google Sign-In failed", e);
                            String msg = e.getLocalizedMessage();
                            callback.onError(msg != null && !msg.trim().isEmpty()
                                    ? msg
                                    : "Google Sign-In failed. Please try again.");
                        }
                    }
                }
        );
    }

    /**
     * Clears Credential Manager state and detaches active listeners BEFORE signing out of FirebaseAuth.
     */
    public static void signOut(
            @NonNull Context context,
            @Nullable Runnable detachListenersBeforeSignOut,
            @Nullable Runnable onComplete) {
        if (detachListenersBeforeSignOut != null) {
            detachListenersBeforeSignOut.run();
        }
        CredentialManager credentialManager = CredentialManager.create(context.getApplicationContext());
        credentialManager.clearCredentialStateAsync(
                new ClearCredentialStateRequest(),
                new CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                new CredentialManagerCallback<>() {
                    @Override
                    public void onResult(Void unused) {
                        FirebaseAuth.getInstance().signOut();
                        if (onComplete != null) {
                            onComplete.run();
                        }
                    }

                    @Override
                    public void onError(@NonNull ClearCredentialException e) {
                        Log.w(TAG, "Failed to clear credential state: " + e.getMessage());
                        FirebaseAuth.getInstance().signOut();
                        if (onComplete != null) {
                            onComplete.run();
                        }
                    }
                }
        );
    }

    private static void handleCredentialResponse(
            @NonNull Credential credential,
            @Nullable AuthCallback callback,
            boolean silent) {
        if (!(credential instanceof CustomCredential)
                || !GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())) {
            if (callback != null) {
                if (silent) {
                    callback.onCancelled();
                } else {
                    callback.onError("Unexpected credential type returned by Google Sign-In.");
                }
            }
            return;
        }

        try {
            GoogleIdTokenCredential googleCred =
                    GoogleIdTokenCredential.createFrom(credential.getData());
            AuthCredential firebaseCred =
                    GoogleAuthProvider.getCredential(googleCred.getIdToken(), null);
            FirebaseAuth.getInstance().signInWithCredential(firebaseCred)
                    .addOnSuccessListener(authResult -> {
                        FirebaseUser user = authResult.getUser();
                        if (user != null) {
                            if (callback != null) {
                                callback.onSuccess(user);
                            }
                        } else if (callback != null) {
                            callback.onError("Firebase sign-in returned no user.");
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "Firebase signInWithCredential failed", e);
                        if (callback != null) {
                            if (silent) {
                                callback.onCancelled();
                            } else {
                                callback.onError(e.getLocalizedMessage() != null
                                        ? e.getLocalizedMessage()
                                        : "Firebase authentication failed.");
                            }
                        }
                    });
        } catch (Exception e) {
            Log.e(TAG, "Failed to parse Google ID token credential", e);
            if (callback != null) {
                if (silent) {
                    callback.onCancelled();
                } else {
                    callback.onError("Unable to verify Google account token.");
                }
            }
        }
    }

    @Nullable
    private static String resolveWebClientId(@NonNull Context context) {
        try {
            String value = context.getString(R.string.default_web_client_id);
            return value.trim().isEmpty() ? null : value.trim();
        } catch (Exception e) {
            Log.w(TAG, "default_web_client_id missing from resources", e);
            return null;
        }
    }
}
