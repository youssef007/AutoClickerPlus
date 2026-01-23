package com.example.android.autoclick;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class PreviewService extends Service {

    public static final String ACTION_UPDATE_SCALE = "com.example.android.autoclick.UPDATE_SCALE";
    public static final String ACTION_UPDATE_STYLE = "com.example.android.autoclick.UPDATE_STYLE";
    public static final String EXTRA_SCALE = "scale";
    public static final String EXTRA_STYLE = "style";

    private WindowManager windowManager;
    private FloatingPanelPreview panelPreview;
    private List<ScatteredButton> scatteredButtons = new ArrayList<>();
    private ScatteredButton menuButton;

    private String currentStyle;
    private float currentScale;

    private BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ACTION_UPDATE_SCALE.equals(intent.getAction())) {
                float scale = intent.getFloatExtra(EXTRA_SCALE, 1.0f);
                updateScale(scale);
            } else if (ACTION_UPDATE_STYLE.equals(intent.getAction())) {
                String style = intent.getStringExtra(EXTRA_STYLE);
                updateStyle(style);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        // Load current settings
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        currentScale = prefs.getFloat(SettingsActivity.KEY_PANEL_SCALE, 1.0f);
        currentStyle = prefs.getString(SettingsActivity.KEY_PANEL_STYLE, SettingsActivity.STYLE_STANDARD);

        // Register receiver
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_UPDATE_SCALE);
        filter.addAction(ACTION_UPDATE_STYLE);
        registerReceiver(updateReceiver, filter);

        // Create preview based on style
        createPreview();
    }

    private void createPreview() {
        if (SettingsActivity.STYLE_SCATTERED.equals(currentStyle)) {
            createScatteredPreview();
        } else {
            createPanelPreview();
        }
    }

    private void createPanelPreview() {
        // Clean up scattered if exists
        cleanupScattered();

        // Create standard panel preview with dummy profiles
        if (panelPreview == null) {
            panelPreview = new FloatingPanelPreview(this, windowManager);
        }

        // Always use dummy profiles for preview
        List<String> dummyProfiles = getDummyProfiles();

        // Check if we're in settings activity
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        boolean inSettings = prefs.getBoolean(SettingsActivity.KEY_PREVIEW_IN_SETTINGS, false);

        if (inSettings) {
            // Position in right side of screen (settings preview area)
            panelPreview.showInSettingsArea(currentScale, dummyProfiles);
        } else {
            panelPreview.showWithProfiles(currentScale, dummyProfiles);
        }
    }


    private void createScatteredPreview() {
        // Clean up panel if exists
        cleanupPanel();

        // Always use dummy profiles for preview
        List<String> dummyProfiles = getDummyProfiles();

        // Check if we're in settings activity
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS_NAME, MODE_PRIVATE);
        boolean inSettings = prefs.getBoolean(SettingsActivity.KEY_PREVIEW_IN_SETTINGS, false);

        // Calculate positions
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;

        int startY, spacing, rightX;

        if (inSettings) {
            // Position in right preview area (2/3 to right)
            int previewAreaStart = (screenWidth * 2) / 3;
            int previewAreaWidth = screenWidth / 3;

            rightX = previewAreaStart + (previewAreaWidth / 2); // Center of preview area
            startY = screenHeight / 4; // Start at 1/4 from top
            spacing = 120; // More spacing between buttons
        } else {
            // Full screen positioning
            rightX = screenWidth - 100;
            startY = 200;
            spacing = 100;
        }

        // Create profile buttons
        for (int i = 0; i < dummyProfiles.size(); i++) {
            String profileName = dummyProfiles.get(i);
            String initials = getInitials(profileName);
            int yPos = startY + (i * spacing);

            ScatteredButton btn = new ScatteredButton(
                    this,
                    windowManager,
                    "preview_profile_" + i, // Use "preview_" prefix to avoid saving positions
                    initials,
                    rightX,
                    yPos
            );

            btn.applyScale(currentScale);
            btn.show();
            scatteredButtons.add(btn);
        }

        // Create menu button
        menuButton = new ScatteredButton(
                this,
                windowManager,
                "preview_menu",
                android.R.drawable.ic_menu_manage,
                0xFF4CAF50,
                rightX,
                startY + (dummyProfiles.size() * spacing) + 60 // Extra space after last button
        );

        menuButton.applyScale(currentScale);
        menuButton.show();
    }



    private List<String> getDummyProfiles() {
        List<String> profiles = new ArrayList<>();
        profiles.add("Profile 1");
        profiles.add("Profile 2");
        profiles.add("Profile 3");
        return profiles;
    }

    private void updateScale(float scale) {
        currentScale = scale;

        if (SettingsActivity.STYLE_SCATTERED.equals(currentStyle)) {
            // Update scattered buttons
            for (ScatteredButton btn : scatteredButtons) {
                btn.applyScale(scale);
            }
            if (menuButton != null) {
                menuButton.applyScale(scale);
            }
        } else {
            // Update panel
            if (panelPreview != null) {
                panelPreview.updateScale(scale);
            }
        }
    }

    private void updateStyle(String style) {
        if (!style.equals(currentStyle)) {
            currentStyle = style;
            createPreview();

            Toast.makeText(this,
                    SettingsActivity.STYLE_SCATTERED.equals(style) ? "Scattered Mode" : "Standard Mode",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void cleanupPanel() {
        if (panelPreview != null) {
            panelPreview.hide();
            panelPreview = null;
        }
    }

    private void cleanupScattered() {
        for (ScatteredButton btn : scatteredButtons) {
            btn.hide();
        }
        scatteredButtons.clear();

        if (menuButton != null) {
            menuButton.hide();
            menuButton = null;
        }
    }

    private String getInitials(String name) {
        if (name == null || name.isEmpty()) return "?";

        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return name.substring(0, Math.min(2, name.length())).toUpperCase();
        } else {
            return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        try {
            unregisterReceiver(updateReceiver);
        } catch (Exception e) {
            e.printStackTrace();
        }

        cleanupPanel();
        cleanupScattered();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
