package com.example.android.autoclick;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

public class FloatingPanelPreview {

    private Context context;
    private WindowManager windowManager;
    private LinearLayout panelView;
    private LinearLayout buttonContainer;
    private WindowManager.LayoutParams params;

    private List<Button> profileButtons = new ArrayList<>();
    private ImageButton closeButton;
    private ImageButton menuButton;

    public FloatingPanelPreview(Context context, WindowManager windowManager) {
        this.context = context;
        this.windowManager = windowManager;
        createPanel();
    }

    private void createPanel() {
        // Create main panel layout
        panelView = new LinearLayout(context);
        panelView.setOrientation(LinearLayout.VERTICAL);
        panelView.setBackground(context.getDrawable(R.drawable.bar_background));

        int padding = (int) (12 * context.getResources().getDisplayMetrics().density);
        panelView.setPadding(padding, padding, padding, padding);

        // Create button container
        buttonContainer = new LinearLayout(context);
        buttonContainer.setOrientation(LinearLayout.VERTICAL);
        buttonContainer.setGravity(Gravity.CENTER);
        panelView.addView(buttonContainer);

        // Add divider
        View divider = new View(context);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                (int) (40 * context.getResources().getDisplayMetrics().density),
                (int) (2 * context.getResources().getDisplayMetrics().density)
        );
        dividerParams.setMargins(
                0,
                (int) (8 * context.getResources().getDisplayMetrics().density),
                0,
                (int) (8 * context.getResources().getDisplayMetrics().density)
        );
        dividerParams.gravity = Gravity.CENTER_HORIZONTAL;
        divider.setLayoutParams(dividerParams);
        divider.setBackgroundColor(0xFF4CAF50);
        panelView.addView(divider);

        // Create close button
        closeButton = new ImageButton(context);
        closeButton.setBackground(context.getDrawable(R.drawable.icon_bg));
        closeButton.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
        closeButton.setColorFilter(0xFFFF4444);
        closeButton.setScaleType(ImageButton.ScaleType.CENTER_INSIDE);
        closeButton.setEnabled(false);
        closeButton.setAlpha(0.5f);

        int iconSize = (int) (40 * context.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        closeParams.gravity = Gravity.CENTER_HORIZONTAL;
        closeParams.setMargins(
                0, 0, 0,
                (int) (8 * context.getResources().getDisplayMetrics().density)
        );
        closeButton.setLayoutParams(closeParams);
        panelView.addView(closeButton);

        // Create menu button
        menuButton = new ImageButton(context);
        menuButton.setBackground(context.getDrawable(R.drawable.icon_bg));
        menuButton.setImageResource(android.R.drawable.ic_menu_manage);
        menuButton.setColorFilter(0xFF4CAF50);
        menuButton.setScaleType(ImageButton.ScaleType.CENTER_INSIDE);
        menuButton.setEnabled(false);
        menuButton.setAlpha(0.5f);

        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        menuParams.gravity = Gravity.CENTER_HORIZONTAL;
        menuButton.setLayoutParams(menuParams);
        panelView.addView(menuButton);

        // Setup window params
        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        params.gravity = Gravity.TOP | Gravity.START;
        params.x = 100;
        params.y = 200;

        // Make draggable
        panelView.setOnTouchListener(new DragTouchListener());
    }

    private Button createProfileButton(String profileName) {
        Button button = new Button(context);

        // Get initials
        String initials = getInitials(profileName);
        button.setText(initials);

        // Style
        button.setBackground(context.getDrawable(R.drawable.icon_bg));
        button.setTextColor(0xFFFFFFFF);
        button.setAllCaps(false);

        // Size
        int size = (int) (52 * context.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(size, size);
        layoutParams.setMargins(
                0, 0, 0,
                (int) (8 * context.getResources().getDisplayMetrics().density)
        );
        layoutParams.gravity = Gravity.CENTER_HORIZONTAL;
        button.setLayoutParams(layoutParams);

        // Remove padding
        button.setPadding(0, 0, 0, 0);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            button.setStateListAnimator(null);
        }

        // Disable for preview
        button.setEnabled(false);
        button.setAlpha(0.8f);

        return button;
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

    public void show(float scale) {
        // Load dummy profiles
        List<String> profiles = new ArrayList<>();
        profiles.add("Profile 1");
        profiles.add("Profile 2");
        profiles.add("Profile 3");

        showWithProfiles(scale, profiles);
    }

    public void showWithProfiles(float scale, List<String> profileNames) {
        // Clear existing buttons
        buttonContainer.removeAllViews();
        profileButtons.clear();

        // Add profile buttons
        for (String profileName : profileNames) {
            Button btn = createProfileButton(profileName);
            buttonContainer.addView(btn);
            profileButtons.add(btn);
        }

        // Show view
        if (panelView.getParent() == null) {
            windowManager.addView(panelView, params);
        }

        updateScale(scale);
    }

    public void hide() {
        if (panelView.getParent() != null) {
            try {
                windowManager.removeView(panelView);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void updateScale(float scale) {
        float density = context.getResources().getDisplayMetrics().density;

        // Scale profile buttons
        int buttonSize = (int) (52 * scale * density);
        float textSize = 12 * scale;
        int margin = (int) (8 * scale * density);

        for (Button btn : profileButtons) {
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(buttonSize, buttonSize);
            layoutParams.setMargins(0, 0, 0, margin);
            layoutParams.gravity = Gravity.CENTER_HORIZONTAL;
            btn.setLayoutParams(layoutParams);
            btn.setTextSize(textSize);
        }

        // Scale close and menu buttons
        int iconSize = (int) (40 * scale * density);

        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        closeParams.gravity = Gravity.CENTER_HORIZONTAL;
        closeParams.setMargins(0, 0, 0, margin);
        closeButton.setLayoutParams(closeParams);

        LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        menuParams.gravity = Gravity.CENTER_HORIZONTAL;
        menuButton.setLayoutParams(menuParams);

        // Scale panel padding
        int padding = (int) (12 * scale * density);
        panelView.setPadding(padding, padding, padding, padding);

        // Update view
        if (panelView.getParent() != null) {
            windowManager.updateViewLayout(panelView, params);
        }
    }

    // Drag listener
    private class DragTouchListener implements View.OnTouchListener {
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;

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
                    windowManager.updateViewLayout(panelView, params);
                    return true;

                case MotionEvent.ACTION_UP:
                    return true;
            }
            return false;
        }
    }

    public void showInSettingsArea(float scale, List<String> profileNames) {
        // Clear existing buttons
        buttonContainer.removeAllViews();
        profileButtons.clear();

        // Add profile buttons
        for (String profileName : profileNames) {
            Button btn = createProfileButton(profileName);
            buttonContainer.addView(btn);
            profileButtons.add(btn);
        }

        // Position in right preview area
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;

        // Calculate right area: assume settings takes 2/3, preview takes 1/3
        // So preview area starts at 2/3 of screen width
        int previewAreaStart = (screenWidth * 2) / 3;
        int previewAreaWidth = screenWidth / 3;

        // Center the panel in the preview area
        params.x = previewAreaStart + (previewAreaWidth / 2) - 50; // Offset for panel width
        params.y = screenHeight / 3; // Position at 1/3 from top

        // Show view
        if (panelView.getParent() == null) {
            windowManager.addView(panelView, params);
        }

        updateScale(scale);
    }


}
