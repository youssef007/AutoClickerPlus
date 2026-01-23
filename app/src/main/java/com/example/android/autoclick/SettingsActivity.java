package com.example.android.autoclick;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private SharedPreferences prefs;
    private SeekBar seekBarSize;
    private TextView tvSizeValue;
    private RadioGroup radioGroupStyle;
    private RadioButton radioStandard, radioScattered;
    private Button btnSave;

    private boolean previewActive = false;
    private boolean wasPanelRunning = false;

    public static final String KEY_PREVIEW_IN_SETTINGS = "preview_in_settings";
    public static final String PREFS_NAME = "FloatingPanelSettings";
    public static final String KEY_PANEL_SCALE = "panel_scale";
    public static final String KEY_PANEL_STYLE = "panel_style";
    public static final String KEY_IS_PREVIEW = "is_preview";
    public static final String KEY_WAS_RUNNING = "was_running";

    public static final String STYLE_STANDARD = "standard";
    public static final String STYLE_SCATTERED = "scattered";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        // Check if panel was running
        wasPanelRunning = isFloatingPanelRunning();

        // Stop main panel if running
        if (wasPanelRunning) {
            Intent stopIntent = new Intent(this, FloatingView.class);
            stopService(stopIntent);

            // Save state
            prefs.edit().putBoolean(KEY_WAS_RUNNING, true).apply();
        }

        initViews();
        loadSettings();
        setupListeners();
        startPreview();
    }

    private void initViews() {
        seekBarSize = findViewById(R.id.seekBarSize);
        tvSizeValue = findViewById(R.id.tvSizeValue);
        radioGroupStyle = findViewById(R.id.radioGroupStyle);
        radioStandard = findViewById(R.id.radioStandard);
        radioScattered = findViewById(R.id.radioScattered);
        btnSave = findViewById(R.id.btnSave);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Floating Panel Settings");
        }
    }

    private void loadSettings() {
        // Load scale (0.5 to 1.5, default 1.0)
        float scale = prefs.getFloat(KEY_PANEL_SCALE, 1.0f);
        int progress = (int) ((scale - 0.5f) * 100);
        seekBarSize.setProgress(progress);
        tvSizeValue.setText(String.format("%.1fx", scale));

        // Load style
        String style = prefs.getString(KEY_PANEL_STYLE, STYLE_STANDARD);
        if (STYLE_SCATTERED.equals(style)) {
            radioScattered.setChecked(true);
        } else {
            radioStandard.setChecked(true);
        }
    }

    private void setupListeners() {
        seekBarSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float scale = 0.5f + (progress / 100.0f);
                tvSizeValue.setText(String.format("%.1fx", scale));

                // Update preview in real-time
                if (fromUser && previewActive) {
                    updatePreviewScale(scale);

                    // Also save temporarily for preview service to use
                    prefs.edit().putFloat(KEY_PANEL_SCALE, scale).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        radioGroupStyle.setOnCheckedChangeListener((group, checkedId) -> {
            // Get selected style
            String newStyle = radioScattered.isChecked() ? STYLE_SCATTERED : STYLE_STANDARD;

            // Save temporarily for preview
            prefs.edit().putString(KEY_PANEL_STYLE, newStyle).apply();

            // Update preview with new style
            if (previewActive) {
                updatePreviewStyle(newStyle);
            }
        });

        btnSave.setOnClickListener(v -> saveSettings());
    }

    private void updatePreviewStyle(String style) {
        // Broadcast style update to preview service
        Intent intent = new Intent(PreviewService.ACTION_UPDATE_STYLE);
        intent.putExtra(PreviewService.EXTRA_STYLE, style);
        sendBroadcast(intent);
    }

    private void clearPreviewPositions() {
        SharedPreferences previewPrefs = getSharedPreferences("ScatteredButtonPositions", MODE_PRIVATE);
        SharedPreferences.Editor editor = previewPrefs.edit();

        // Remove all preview_ prefixed positions
        for (int i = 0; i < 10; i++) { // Clear up to 10 preview buttons
            editor.remove("preview_profile_" + i + "_x");
            editor.remove("preview_profile_" + i + "_y");
        }
        editor.remove("preview_menu_x");
        editor.remove("preview_menu_y");

        editor.apply();
    }


    private void startPreview() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Overlay permission required for preview", Toast.LENGTH_SHORT).show();
            return;
        }

        // Clear preview positions to reset to defaults
        clearPreviewPositions();

        // Get current selections
        float scale = 0.5f + (seekBarSize.getProgress() / 100.0f);
        String style = radioScattered.isChecked() ? STYLE_SCATTERED : STYLE_STANDARD;

        // Save temporary preview settings
        SharedPreferences.Editor editor = prefs.edit();
        editor.putFloat(KEY_PANEL_SCALE, scale);
        editor.putString(KEY_PANEL_STYLE, style);
        editor.putBoolean(KEY_IS_PREVIEW, true);
        editor.putBoolean(KEY_PREVIEW_IN_SETTINGS, true);
        editor.apply();

        // Start preview service
        Intent intent = new Intent(this, PreviewService.class);
        startService(intent);
        previewActive = true;
    }



    private void stopPreview() {
        Intent intent = new Intent(this, PreviewService.class);
        stopService(intent);
        previewActive = false;

        // Clear preview flag
        prefs.edit().putBoolean(KEY_IS_PREVIEW, false).apply();
    }

    private void updatePreviewScale(float scale) {
        // Broadcast scale update to preview service
        Intent intent = new Intent(PreviewService.ACTION_UPDATE_SCALE);
        intent.putExtra(PreviewService.EXTRA_SCALE, scale);
        sendBroadcast(intent);
    }

    private void saveSettings() {
        // Save scale
        float scale = 0.5f + (seekBarSize.getProgress() / 100.0f);

        // Save style
        String style = radioScattered.isChecked() ? STYLE_SCATTERED : STYLE_STANDARD;

        SharedPreferences.Editor editor = prefs.edit();
        editor.putFloat(KEY_PANEL_SCALE, scale);
        editor.putString(KEY_PANEL_STYLE, style);
        editor.putBoolean(KEY_IS_PREVIEW, false);
        editor.apply();

        Toast.makeText(this, "Settings saved!", Toast.LENGTH_SHORT).show();
        stopPreview();

        // Restart panel if it was running before
        restartPanelIfNeeded();

        finish();
    }

    private void restartPanelIfNeeded() {
        boolean wasRunning = prefs.getBoolean(KEY_WAS_RUNNING, false);

        if (wasRunning || wasPanelRunning) {
            // Clear flag
            prefs.edit().putBoolean(KEY_WAS_RUNNING, false).apply();

            // Start panel with new settings
            Intent intent = new Intent(this, FloatingView.class);
            startService(intent);

            Toast.makeText(this, "Panel restarted with new settings", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isFloatingPanelRunning() {
        // Use static flag (more reliable)
        return FloatingView.isServiceRunning();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (previewActive) {
            stopPreview();
        }

        // If we didn't save, restore panel if it was running
        if (wasPanelRunning && !isFinishing()) {
            restartPanelIfNeeded();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        // Restore panel when using back navigation
        if (wasPanelRunning) {
            prefs.edit().putBoolean(KEY_WAS_RUNNING, true).apply();
            restartPanelIfNeeded();
        }
        stopPreview();
        finish();
        return true;
    }

    @Override
    public void onBackPressed() {
        // Restore panel when using back button
        if (wasPanelRunning) {
            prefs.edit().putBoolean(KEY_WAS_RUNNING, true).apply();
            restartPanelIfNeeded();
        }
        stopPreview();
        super.onBackPressed();
    }

    // Helper methods
    public static float getPanelScale(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getFloat(KEY_PANEL_SCALE, 1.0f);
    }

    public static String getPanelStyle(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(KEY_PANEL_STYLE, STYLE_STANDARD);
    }

    public static boolean isPreviewMode(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_IS_PREVIEW, false);
    }
}
