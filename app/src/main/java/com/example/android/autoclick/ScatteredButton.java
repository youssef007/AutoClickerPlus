package com.example.android.autoclick;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;

public class ScatteredButton {

    public enum ButtonType {
        PROFILE,  // Circular button with text (initials)
        ICON      // Circular button with icon
    }

    // ✅ NEW: Interface for preview callbacks
    public interface PreviewListener {
        void onPreviewStart();
        void onPreviewEnd();
    }

    private Context context;
    private WindowManager windowManager;
    private View buttonView;
    private Button textButton;
    private ImageButton iconButton;
    private WindowManager.LayoutParams params;

    private ButtonType buttonType;
    private String buttonId;
    private int defaultX;
    private int defaultY;

    private PreviewListener previewListener; // ✅ NEW

    private static final String PREFS_NAME = "ScatteredButtonPositions";

    // Constructor for PROFILE buttons (with text)
    public ScatteredButton(Context context, WindowManager windowManager, String buttonId,
                           String text, int defaultX, int defaultY) {
        this.context = context;
        this.windowManager = windowManager;
        this.buttonId = buttonId;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.buttonType = ButtonType.PROFILE;

        createProfileButton(text);
        loadPosition();
    }

    // Constructor for ICON buttons (menu, settings, etc)
    public ScatteredButton(Context context, WindowManager windowManager, String buttonId,
                           int iconRes, int tintColor, int defaultX, int defaultY) {
        this.context = context;
        this.windowManager = windowManager;
        this.buttonId = buttonId;
        this.defaultX = defaultX;
        this.defaultY = defaultY;
        this.buttonType = ButtonType.ICON;

        createIconButton(iconRes, tintColor);
        loadPosition();
    }

    private void createProfileButton(String text) {
        buttonView = LayoutInflater.from(context).inflate(R.layout.scattered_button, null);
        textButton = buttonView.findViewById(R.id.scatteredTextButton);
        iconButton = buttonView.findViewById(R.id.scatteredIconButton);

        textButton.setVisibility(View.VISIBLE);
        iconButton.setVisibility(View.GONE);

        textButton.setText(text);
        textButton.setAllCaps(false);

        // Remove default padding/insets
        textButton.setPadding(0, 0, 0, 0);
        textButton.setMinWidth(0);
        textButton.setMinHeight(0);
        textButton.setMinimumWidth(0);
        textButton.setMinimumHeight(0);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            textButton.setStateListAnimator(null);
        }

        setupWindowParams();
        textButton.setOnTouchListener(new DragTouchListener());
    }

    private void createIconButton(int iconRes, int tintColor) {
        buttonView = LayoutInflater.from(context).inflate(R.layout.scattered_button, null);
        textButton = buttonView.findViewById(R.id.scatteredTextButton);
        iconButton = buttonView.findViewById(R.id.scatteredIconButton);

        textButton.setVisibility(View.GONE);
        iconButton.setVisibility(View.VISIBLE);

        iconButton.setImageResource(iconRes);
        iconButton.setColorFilter(tintColor);

        setupWindowParams();
        iconButton.setOnTouchListener(new DragTouchListener());
    }

    private void setupWindowParams() {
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
        params.x = defaultX;
        params.y = defaultY;
    }

    public void show() {
        if (buttonView.getParent() == null) {
            windowManager.addView(buttonView, params);
        }
    }

    public void hide() {
        if (buttonView.getParent() != null) {
            try {
                windowManager.removeView(buttonView);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void setOnClickListener(View.OnClickListener listener) {
        if (buttonType == ButtonType.PROFILE) {
            textButton.setOnClickListener(listener);
        } else {
            iconButton.setOnClickListener(listener);
        }
    }

    public void setOnLongClickListener(View.OnLongClickListener listener) {
        if (buttonType == ButtonType.PROFILE) {
            textButton.setOnLongClickListener(listener);
        } else {
            iconButton.setOnLongClickListener(listener);
        }
    }

    // ✅ NEW: Set preview listener
    public void setPreviewListener(PreviewListener listener) {
        this.previewListener = listener;
    }

    public void applyScale(float scale) {
        int size = (int) (52 * scale * context.getResources().getDisplayMetrics().density);
        float textSize = 12 * scale;

        if (buttonType == ButtonType.PROFILE) {
            android.widget.FrameLayout.LayoutParams layoutParams =
                    new android.widget.FrameLayout.LayoutParams(size, size);
            textButton.setLayoutParams(layoutParams);
            textButton.setTextSize(textSize);
        } else {
            android.widget.FrameLayout.LayoutParams layoutParams =
                    new android.widget.FrameLayout.LayoutParams(size, size);
            iconButton.setLayoutParams(layoutParams);
        }

        if (buttonView.getParent() != null) {
            windowManager.updateViewLayout(buttonView, params);
        }
    }

    private void loadPosition() {
        // Preview buttons always use default positions
        if (buttonId.startsWith("preview_")) {
            params.x = defaultX;
            params.y = defaultY;
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        params.x = prefs.getInt(buttonId + "_x", defaultX);
        params.y = prefs.getInt(buttonId + "_y", defaultY);
    }

    private void savePosition() {
        // Don't save positions for preview buttons
        if (buttonId.startsWith("preview_")) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putInt(buttonId + "_x", params.x)
                .putInt(buttonId + "_y", params.y)
                .apply();
    }

    // Drag listener with long press detection
    // Drag listener with long press detection
    private class DragTouchListener implements View.OnTouchListener {
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;
        private boolean isLongPressing = false;
        private boolean longPressTriggered = false; // ✅ NEW: Track if long press was triggered
        private android.os.Handler longPressHandler = new android.os.Handler();

        private Runnable longPressRunnable = new Runnable() {
            @Override
            public void run() {
                // ✅ Long press detected - show preview
                isLongPressing = true;
                longPressTriggered = true; // ✅ Mark that long press was triggered
                if (previewListener != null) {
                    previewListener.onPreviewStart();
                }
            }
        };

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.x;
                    initialY = params.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    isLongPressing = false;
                    longPressTriggered = false; // ✅ Reset

                    // ✅ Start long press timer (500ms)
                    longPressHandler.postDelayed(longPressRunnable, 500);

                    return false; // Let click events through

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 10 || deltaY > 10) {
                        isDragging = true;

                        // ✅ Only cancel long press if it hasn't triggered yet
                        if (!longPressTriggered) {
                            longPressHandler.removeCallbacks(longPressRunnable);
                        }
                        // ✅ If long press already triggered, keep preview visible while dragging
                    }

                    if (isDragging) {
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(buttonView, params);
                    }
                    return isDragging;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    // ✅ Cancel long press timer
                    longPressHandler.removeCallbacks(longPressRunnable);

                    // ✅ Hide preview only on release
                    if ((isLongPressing || longPressTriggered) && previewListener != null) {
                        previewListener.onPreviewEnd();
                    }

                    if (isDragging) {
                        savePosition();
                        isDragging = false;
                        isLongPressing = false;
                        longPressTriggered = false;
                        return true; // Consume if dragged
                    }

                    isLongPressing = false;
                    longPressTriggered = false;
                    return false; // Let click through
            }
            return false;
        }
    }

}
