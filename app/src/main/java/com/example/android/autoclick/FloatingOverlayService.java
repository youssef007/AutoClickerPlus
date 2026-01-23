package com.example.android.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class FloatingOverlayService extends AccessibilityService {
    private static final String TAG = "FloatingOverlayService";

    private WindowManager windowManager;
    private View floatingPanel;
    private WindowManager.LayoutParams params;
    private ProfileManager profileManager;
    private TextView tvStatus;
    private LinearLayout profileContainer;
    private Button btnRecord, btnClose;

    private int initialX, initialY;
    private float initialTouchX, initialTouchY;

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "FloatingOverlayService created");

        profileManager = new ProfileManager(this);
        createFloatingPanel();
    }

    private void createFloatingPanel() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        // Inflate floating layout
        floatingPanel = LayoutInflater.from(this).inflate(R.layout.floating_panel, null);

        // WindowManager params for overlay (works on Android 8.0+)
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 50;
        params.y = 200;

        // Make panel clickable and draggable
        makeDraggableAndClickable();

        // Setup UI components
        setupUI();

        // Add to window
        windowManager.addView(floatingPanel, params);

        updateStatus("Ready (" + profileManager.getProfileNames().size() + " profiles)");
        Toast.makeText(this, "Floating panel active! Drag & tap profiles", Toast.LENGTH_SHORT).show();
    }

    private void setupUI() {
        tvStatus = floatingPanel.findViewById(R.id.tvStatus);
        profileContainer = floatingPanel.findViewById(R.id.profileContainer);
        btnRecord = floatingPanel.findViewById(R.id.btnRecord);
        btnClose = floatingPanel.findViewById(R.id.btnClose);

        // Record button: opens main app for recording
        btnRecord.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            updateStatus("Record in main app");
        });

        // Close button
        btnClose.setOnClickListener(v -> {
            stopSelf();
            updateStatus("Closed");
        });

        // Populate profile buttons
        populateProfileButtons();
    }

    private void populateProfileButtons() {
        profileContainer.removeAllViews();
        List<String> profileNames = profileManager.getProfileNames();

        if (profileNames.isEmpty()) {
            TextView emptyText = new TextView(this);
            emptyText.setText("No profiles\nTap Record");
            emptyText.setTextSize(10);
            emptyText.setPadding(8, 8, 8, 8);
            profileContainer.addView(emptyText);
            return;
        }

        // Show first 4 profiles (quick access)
        for (int i = 0; i < Math.min(4, profileNames.size()); i++) {
            String profileName = profileNames.get(i);
            Button profileBtn = createProfileButton(profileName);
            profileContainer.addView(profileBtn);
        }

        if (profileNames.size() > 4) {
            TextView moreText = new TextView(this);
            moreText.setText("...+" + (profileNames.size() - 4) + " more");
            moreText.setTextSize(9);
            moreText.setPadding(8, 4, 8, 4);
            profileContainer.addView(moreText);
        }
    }

    private Button createProfileButton(String profileName) {
        Button btn = new Button(this);
        ClickProfile profile = profileManager.loadProfile(profileName);
        if (profile == null) return btn;

        btn.setText(profileName + "\n(" + profile.getClickCount() + ")");
        btn.setTextSize(10);
        btn.setPadding(8, 6, 8, 6);

        // Colorful backgrounds
        int[] colors = {
                0xFF2196F3, // Blue
                0xFF4CAF50, // Green
                0xFFFF9800, // Orange
                0xFF9C27B0  // Purple
        };
        btn.setBackgroundColor(colors[profileName.hashCode() % colors.length]);
        btn.setTextColor(0xFFFFFFFF);

        // Play profile on click
        btn.setOnClickListener(v -> {
            playProfile(profileName);
            updateStatus("Playing " + profileName);
        });

        // Refresh profiles on long click
        btn.setOnLongClickListener(v -> {
            populateProfileButtons();
            updateStatus("Profiles refreshed");
            return true;
        });

        return btn;
    }

    private void playProfile(String profileName) {
        // Reuse your existing ClickService!
        Intent intent = new Intent(this, ClickService.class);
        intent.setAction(ClickService.ACTION_PLAY_PROFILE);
        intent.putExtra(ClickService.EXTRA_PROFILE_NAME, profileName);
        startService(intent);

        Log.d(TAG, "Playing profile: " + profileName);
    }

    private void makeDraggableAndClickable() {
        floatingPanel.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = params.x;
                        initialY = params.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(floatingPanel, params);
                        return true;
                }
                return false;
            }
        });
    }

    private void updateStatus(String status) {
        if (tvStatus != null) {
            tvStatus.post(() -> tvStatus.setText(status));
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (floatingPanel != null && windowManager != null) {
            windowManager.removeView(floatingPanel);
        }
        Log.d(TAG, "FloatingOverlayService destroyed");
    }

    // Required AccessibilityService overrides (empty for overlay only)
    @Override
    public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
