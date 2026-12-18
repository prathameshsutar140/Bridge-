package com.example;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.bridge.ai.AppCheckHelper;
import com.example.bridge.cloud.GoogleAuthManager;
import com.example.bridge.data.preferences.BridgePreferences;
import com.example.bridge.ui.cloud.CloudSyncViewModel;
import com.example.databinding.ActivityMainBinding;

/**
 * Single-activity host for BRIDGE navigation, edge-to-edge system insets,
 * App Check bootstrap, silent Google credential restoration, and accessibility font scaling.
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void attachBaseContext(Context newBase) {
        BridgePreferences prefs = new BridgePreferences(newBase);
        float userScale = prefs.getFontScale();
        Configuration config = new Configuration(newBase.getResources().getConfiguration());
        if (Math.abs(userScale - 1.0f) > 0.01f) {
            config.fontScale = config.fontScale * userScale;
        }
        Context updatedContext = newBase.createConfigurationContext(config);
        super.attachBaseContext(updatedContext);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppCheckHelper.configureAppCheck(this, getIntent());
        EdgeToEdge.enable(this);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        new ViewModelProvider(this).get(CloudSyncViewModel.class);
        if (!GoogleAuthManager.isSignedIn()) {
            GoogleAuthManager.attemptAutoSignIn(this, null);
        }

        applySystemBarInsets();
        setupNavigation();
    }

    private void applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer, (view, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            boolean navVisible = binding.bottomNavigation.getVisibility() == View.VISIBLE;
            boolean imeVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime());

            binding.bottomNavigation.setPadding(
                    systemBars.left,
                    0,
                    systemBars.right,
                    systemBars.bottom
            );

            int bottomPadding;
            if (navVisible) {
                int navHeight = binding.bottomNavigation.getHeight();
                bottomPadding = imeVisible ? Math.max(0, ime.bottom - navHeight) : 0;
            } else {
                bottomPadding = Math.max(systemBars.bottom, ime.bottom);
            }

            binding.navHostFragment.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    bottomPadding
            );
            return windowInsets;
        });
    }

    private void setupNavigation() {
        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.navHostFragment);
        if (navHostFragment == null) {
            return;
        }
        NavController navController = navHostFragment.getNavController();
        NavigationUI.setupWithNavController(binding.bottomNavigation, navController);

        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            int id = destination.getId();
            boolean showBottomBar = id == R.id.homeFragment
                    || id == R.id.textTranslatorFragment
                    || id == R.id.languagePacksFragment
                    || id == R.id.settingsFragment;
            binding.bottomNavigation.setVisibility(showBottomBar ? View.VISIBLE : View.GONE);
            ViewCompat.requestApplyInsets(binding.rootContainer);
        });
    }
}
