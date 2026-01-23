package com.example.android.autoclick;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class FloatingView extends Service {

    private static boolean isRunning = false;
    private WindowManager windowManager;
    private LinearLayout floatingBar;
    private LinearLayout profileButtonsContainer;
    private Button btnExpand;

    // Expanded menu buttons
    private LinearLayout expandedMenu;
    private Button btnRecord, btnEdit, btnDelete, btnClose, btnShrink;

    // Recording mode views
    private View stopRecordButton;
    private FrameLayout clickDotsContainer;

    // State
    private ProfileManager profileManager;
    private boolean isExpanded = false;
    private boolean isRecording = false;
    private ClickProfile recordingProfile;
    private List<ImageView> clickDots = new ArrayList<>();

    private WindowManager.LayoutParams barParams, stopBtnParams, dotsParams;


    // Scattered mode
    private boolean isScatteredMode = false;
    private List<ScatteredButton> scatteredButtons = new ArrayList<>();
    private ScatteredButton menuButton;
    private View scatteredMenu;
    private boolean isMenuVisible = false;

    private List<View> stickyPreviewDots = new ArrayList<>();
    // Edit mode
    private boolean isEditingProfile = false;
    private ClickProfile editingProfile;
    private List<EditableDot> editableDots = new ArrayList<>();
    private View doneEditButton;
    private WindowManager.LayoutParams doneEditParams;



    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("FloatingView", "Service onCreate called");

        // Don't start if settings activity is in preview mode
        if (SettingsActivity.isPreviewMode(this)) {
            Log.w("FloatingView", "Preview mode active, stopping FloatingView");
            stopSelf();
            return;
        }

        // Prevent multiple instances
        if (windowManager != null) {
            Log.w("FloatingView", "Service already running, ignoring onCreate");
            return;
        }

        // Mark as running
        isRunning = true;

        profileManager = new ProfileManager(this);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        // Load settings
        float panelScale = SettingsActivity.getPanelScale(this);
        String panelStyle = SettingsActivity.getPanelStyle(this);

        if (SettingsActivity.STYLE_SCATTERED.equals(panelStyle)) {
            createScatteredButtons(panelScale);
        } else {
            createFloatingBar();
            // Don't apply scale - it breaks touch events
        }

        createExpandedMenu();
        createRecordingViews();

        isRecording = false;
        isExpanded = false;
    }

    public static boolean isServiceRunning() {
        return isRunning;
    }

    private void createScatteredButtons(float scale) {
        isScatteredMode = true;

        // Load profiles
        List<String> profileNames = profileManager.getProfileNames();

        // Default positions for buttons (right side, vertically spaced)
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int startY = 200;
        int spacing = 100;
        int rightX = screenWidth - 100;

        // Create profile buttons
        for (int i = 0; i < profileNames.size(); i++) {
            String profileName = profileNames.get(i);
            String initials = getInitials(profileName);
            int yPos = startY + (i * spacing);

            ScatteredButton profileButton = new ScatteredButton(
                    this,
                    windowManager,
                    "profile_" + profileName,
                    initials,
                    rightX,
                    yPos
            );

            profileButton.applyScale(scale);

            // Click to play
            profileButton.setOnClickListener(v -> {
                playProfile(profileName);
                Toast.makeText(this, "Playing: " + profileName, Toast.LENGTH_SHORT).show();
            });

            // ✅ NEW: Preview listener for long press
            profileButton.setPreviewListener(new ScatteredButton.PreviewListener() {
                @Override
                public void onPreviewStart() {
                    showProfileDotsSticky(profileName);
                }

                @Override
                public void onPreviewEnd() {
                    hideProfileDotsSticky();
                }
            });

            profileButton.show();
            scatteredButtons.add(profileButton);
        }

        // Create menu button (settings/options icon)
        menuButton = new ScatteredButton(
                this,
                windowManager,
                "menu_button",
                android.R.drawable.ic_menu_manage,
                0xFF4CAF50,
                rightX,
                startY + (profileNames.size() * spacing) + 50
        );

        menuButton.applyScale(scale);
        menuButton.setOnClickListener(v -> toggleScatteredMenu());
        menuButton.show();

        // Create scattered menu (hidden by default)
        createScatteredMenu(scale);
    }

    private void showProfileDotsSticky(String profileName) {
        hideProfileDotsSticky();

        ClickProfile profile = profileManager.loadProfile(profileName);
        if (profile == null || profile.actions.isEmpty()) {
            return;
        }

        int actionNumber = 1;
        for (ClickProfile.ClickAction action : profile.actions) {
            if (action.type == ClickProfile.ClickAction.TYPE_CLICK) {
                // Show numbered dot for click
                View dotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
                TextView dotNumber = dotView.findViewById(R.id.dotNumber);
                dotNumber.setText(String.valueOf(actionNumber));

                WindowManager.LayoutParams dotParams = new WindowManager.LayoutParams(
                        60, 60,
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                : WindowManager.LayoutParams.TYPE_PHONE,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT
                );

                dotParams.x = (int) action.x - 30;
                dotParams.y = (int) action.y - 30;
                dotParams.gravity = Gravity.TOP | Gravity.START;

                windowManager.addView(dotView, dotParams);
                stickyPreviewDots.add(dotView); // ✅ FIXED: Add the whole view

            } else if (action.type == ClickProfile.ClickAction.TYPE_DRAG) {
                // Show drag trace
                DragTraceView traceView = new DragTraceView(this, action.pathPoints, actionNumber);

                WindowManager.LayoutParams traceParams = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                : WindowManager.LayoutParams.TYPE_PHONE,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT
                );

                traceParams.gravity = Gravity.TOP | Gravity.START;

                windowManager.addView(traceView, traceParams);
                stickyPreviewDots.add(traceView); // ✅ FIXED: Add trace view directly
            }

            actionNumber++;
        }

        Toast.makeText(this, profileName + ": " + profile.actions.size() + " actions", Toast.LENGTH_SHORT).show();
    }

    private void hideProfileDotsSticky() {
        for (View view : stickyPreviewDots) {
            if (view != null && view.getParent() != null) {
                try {
                    windowManager.removeView(view);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
        stickyPreviewDots.clear();
    }

    private void reloadScatteredButtons() {
        if (!isScatteredMode) return;

        // Clean up existing scattered buttons
        for (ScatteredButton btn : scatteredButtons) {
            btn.hide();
        }
        scatteredButtons.clear();

        // Recreate with current scale
        float scale = SettingsActivity.getPanelScale(this);

        // Load profiles
        List<String> profileNames = profileManager.getProfileNames();

        // Default positions
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int startY = 200;
        int spacing = 100;
        int rightX = screenWidth - 100;

        // Create profile buttons
        for (int i = 0; i < profileNames.size(); i++) {
            String profileName = profileNames.get(i);
            String initials = getInitials(profileName);
            int yPos = startY + (i * spacing);

            ScatteredButton profileButton = new ScatteredButton(
                    this,
                    windowManager,
                    "profile_" + profileName,
                    initials,
                    rightX,
                    yPos
            );

            profileButton.applyScale(scale);

            // Click to play
            profileButton.setOnClickListener(v -> {
                playProfile(profileName);
                Toast.makeText(this, "Playing: " + profileName, Toast.LENGTH_SHORT).show();
            });

            // ✅ Preview listener for long press
            profileButton.setPreviewListener(new ScatteredButton.PreviewListener() {
                @Override
                public void onPreviewStart() {
                    showProfileDotsSticky(profileName);
                }

                @Override
                public void onPreviewEnd() {
                    hideProfileDotsSticky();
                }
            });

            profileButton.show();
            scatteredButtons.add(profileButton);
        }

        // Update menu button position
        if (menuButton != null) {
            menuButton.hide();
        }

        menuButton = new ScatteredButton(
                this,
                windowManager,
                "menu_button",
                android.R.drawable.ic_menu_manage,
                0xFF4CAF50,
                rightX,
                startY + (profileNames.size() * spacing) + 50
        );

        menuButton.applyScale(scale);
        menuButton.setOnClickListener(v -> toggleScatteredMenu());
        menuButton.show();
    }



    private void createFloatingBar() {
        floatingBar = (LinearLayout) LayoutInflater.from(this).inflate(R.layout.floating_bar, null);

        // Get scale
        float scale = SettingsActivity.getPanelScale(this);
        int buttonSize = (int) (44 * scale * getResources().getDisplayMetrics().density);

        profileButtonsContainer = floatingBar.findViewById(R.id.profileButtonsContainer);
        LinearLayout expandedContainer = floatingBar.findViewById(R.id.expandedContainer);
        ImageButton btnClose = floatingBar.findViewById(R.id.btnClose);
        ImageButton btnExpandToggle = floatingBar.findViewById(R.id.btnExpandToggle);
        ImageButton btnSettings = floatingBar.findViewById(R.id.btnSettings);
        ImageButton btnAddProfile = floatingBar.findViewById(R.id.btnAddProfile);
        ImageButton btnDeleteProfile = floatingBar.findViewById(R.id.btnDeleteProfile);

        // Apply scale to all buttons
        scaleButton(btnClose, buttonSize);
        scaleButton(btnExpandToggle, buttonSize);
        scaleButton(btnSettings, buttonSize);
        scaleButton(btnAddProfile, buttonSize);
        scaleButton(btnDeleteProfile, buttonSize);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        barParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        barParams.gravity = Gravity.CENTER_VERTICAL | Gravity.END;
        barParams.x = 0;
        barParams.y = 0;

        // ✅ FIX: Make whole bar draggable
        floatingBar.setOnTouchListener(new PanelDragListener());

        // ✅ Button listeners with drag support
        btnClose.setOnTouchListener(new ButtonWithDragListener(v -> cleanupAndStop()));

        btnExpandToggle.setOnTouchListener(new ButtonWithDragListener(v -> {
            if (expandedContainer.getVisibility() == View.VISIBLE) {
                expandedContainer.setVisibility(View.GONE);
                btnExpandToggle.setImageResource(R.drawable.ic_expand_arrow);
            } else {
                expandedContainer.setVisibility(View.VISIBLE);
                btnExpandToggle.setImageResource(R.drawable.ic_shrink_arrow);
            }
        }));

        btnSettings.setOnTouchListener(new ButtonWithDragListener(v -> showSettingsDialog()));

        btnAddProfile.setOnTouchListener(new ButtonWithDragListener(v -> startRecording()));

        btnDeleteProfile.setOnTouchListener(new ButtonWithDragListener(v -> showDeleteDialog()));

        windowManager.addView(floatingBar, barParams);
        loadProfileButtons();
    }


    private void createScatteredMenu(float scale) {
        scatteredMenu = LayoutInflater.from(this).inflate(R.layout.scattered_menu, null);

        ImageButton btnMenuSettings = scatteredMenu.findViewById(R.id.btnMenuSettings);
        ImageButton btnMenuAdd = scatteredMenu.findViewById(R.id.btnMenuAdd);
        ImageButton btnMenuDelete = scatteredMenu.findViewById(R.id.btnMenuDelete);
        ImageButton btnMenuClose = scatteredMenu.findViewById(R.id.btnMenuClose);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        WindowManager.LayoutParams menuParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        menuParams.gravity = Gravity.CENTER;

        // Button listeners
        btnMenuSettings.setOnClickListener(v -> {
            toggleScatteredMenu();
            showSettingsDialog();
        });

        btnMenuAdd.setOnClickListener(v -> {
            toggleScatteredMenu();
            startRecording();
        });

        btnMenuDelete.setOnClickListener(v -> {
            toggleScatteredMenu();
            showDeleteDialog();
        });

        btnMenuClose.setOnClickListener(v -> {
            toggleScatteredMenu();
            cleanupAndStop();
        });

        // Apply scale to buttons
        int buttonSize = (int) (48 * scale * getResources().getDisplayMetrics().density);
        scaleMenuButton(btnMenuSettings, buttonSize);
        scaleMenuButton(btnMenuAdd, buttonSize);
        scaleMenuButton(btnMenuDelete, buttonSize);
        scaleMenuButton(btnMenuClose, buttonSize);

        windowManager.addView(scatteredMenu, menuParams);
    }


    private void scaleMenuButton(ImageButton button, int size) {
        android.widget.LinearLayout.LayoutParams params =
                new android.widget.LinearLayout.LayoutParams(size, size);
        params.setMargins(0, 0, 0, (int) (8 * getResources().getDisplayMetrics().density));
        button.setLayoutParams(params);
    }

    private void toggleScatteredMenu() {
        isMenuVisible = !isMenuVisible;
        scatteredMenu.setVisibility(isMenuVisible ? View.VISIBLE : View.GONE);
    }

    private void showProfilePreview(String profileName) {
        ClickProfile profile = profileManager.loadProfile(profileName);
        if (profile == null || profile.actions.isEmpty()) {
            Toast.makeText(this, "No clicks in " + profileName, Toast.LENGTH_SHORT).show();
            return;
        }

        // Show dots temporarily
        List<ImageView> previewDots = new ArrayList<>();

        for (ClickProfile.ClickAction action : profile.actions) {
            ImageView dot = new ImageView(this);
            dot.setImageResource(R.drawable.red_dot);

            WindowManager.LayoutParams dotParams = new WindowManager.LayoutParams(
                    60, 60,
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
            );
            dotParams.x = (int) action.x - 30;
            dotParams.y = (int) action.y - 30;
            dotParams.gravity = Gravity.TOP | Gravity.START;

            windowManager.addView(dot, dotParams);
            previewDots.add(dot);
        }

        Toast.makeText(this, profileName + " (" + profile.actions.size() + " clicks)", Toast.LENGTH_SHORT).show();

        // Hide after 2 seconds
        new android.os.Handler().postDelayed(() -> {
            for (ImageView dot : previewDots) {
                if (dot.getParent() != null) {
                    try {
                        windowManager.removeView(dot);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            }
        }, 2000);
    }


    // Helper method to scale individual buttons
    private void scaleButton(ImageButton button, int size) {
        if (button == null) return;

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(0, 0, 0, (int) (8 * getResources().getDisplayMetrics().density));
        button.setLayoutParams(params);
    }


    private void cleanupAndStop() {
        // Stop any ongoing recording
        if (isRecording) {
            isRecording = false;

            try {
                if (stopRecordButton != null && stopRecordButton.getParent() != null) {
                    windowManager.removeView(stopRecordButton);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            try {
                if (clickDotsContainer != null && clickDotsContainer.getParent() != null) {
                    windowManager.removeView(clickDotsContainer);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // Remove floating bar
        try {
            if (floatingBar != null && floatingBar.getParent() != null) {
                windowManager.removeView(floatingBar);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Remove expanded menu
        try {
            if (expandedMenu != null && expandedMenu.getParent() != null) {
                windowManager.removeView(expandedMenu);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Stop the service
        stopSelf();
    }


    private void createExpandedMenu() {
        expandedMenu = new LinearLayout(this);
        expandedMenu.setOrientation(LinearLayout.VERTICAL);
        expandedMenu.setBackgroundColor(0xDD2196F3); // Semi-transparent blue
        expandedMenu.setPadding(16, 16, 16, 16);
        expandedMenu.setVisibility(View.GONE);

        btnRecord = createMenuButton("📍 Record", v -> startRecording());
        btnEdit = createMenuButton("✏ Edit", v -> Toast.makeText(this, "Edit feature coming soon", Toast.LENGTH_SHORT).show());
        btnDelete = createMenuButton("🗑 Delete", v -> showDeleteDialog());
        btnShrink = createMenuButton("⬇ Shrink", v -> toggleExpanded());
        btnClose = createMenuButton("❌ Close", v -> stopSelf());

        expandedMenu.addView(btnRecord);
        expandedMenu.addView(btnEdit);
        expandedMenu.addView(btnDelete);
        expandedMenu.addView(btnShrink);
        expandedMenu.addView(btnClose);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.CENTER;

        windowManager.addView(expandedMenu, params);
    }

    private void createRecordingViews() {
        // Floating Stop button (for recording)
        stopRecordButton = LayoutInflater.from(this).inflate(R.layout.stop_record_button, null);
        ImageButton btnStopRecord = stopRecordButton.findViewById(R.id.btnStopRecord);

        int layoutFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        stopBtnParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        stopBtnParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        stopBtnParams.y = 50;

        // Attach drag/click listener
        btnStopRecord.setOnTouchListener(new StopButtonDragListener(stopBtnParams, stopRecordButton));

        // ✅ NEW: Done edit button (for editing mode)
        doneEditButton = LayoutInflater.from(this).inflate(R.layout.done_edit_button, null);
        ImageButton btnDoneEdit = doneEditButton.findViewById(R.id.btnDoneEdit);
        ImageButton btnCancelEdit = doneEditButton.findViewById(R.id.btnCancelEdit);

        doneEditParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );

        doneEditParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        doneEditParams.y = 50;

        btnDoneEdit.setOnClickListener(v -> saveEditedProfile());
        btnCancelEdit.setOnClickListener(v -> cancelEditProfile());

        // Click dots container (fullscreen overlay)
        clickDotsContainer = new FrameLayout(this);
        clickDotsContainer.setBackgroundColor(Color.TRANSPARENT);

        dotsParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
        );

        dotsParams.gravity = Gravity.TOP | Gravity.START;
    }


    private void loadProfileButtons() {
        // Don't reload if in scattered mode
        if (isScatteredMode) return;

        profileButtonsContainer.removeAllViews();
        List<String> profileNames = profileManager.getProfileNames();

        // Get scale from settings
        float scale = SettingsActivity.getPanelScale(this);
        int buttonSize = (int) (44 * scale * getResources().getDisplayMetrics().density);
        int margin = (int) (8 * getResources().getDisplayMetrics().density);

        if (profileNames.isEmpty()) {
            TextView emptyText = new TextView(this);
            emptyText.setText("No\nProfiles");
            emptyText.setTextSize(10 * scale);
            emptyText.setTextColor(0xFF888888);
            emptyText.setGravity(Gravity.CENTER);
            emptyText.setPadding(8, 8, 8, 8);
            profileButtonsContainer.addView(emptyText);
            return;
        }

        for (String profileName : profileNames) {
            Button profileBtn = new Button(this);
            profileBtn.setText(getInitials(profileName));
            profileBtn.setTextSize(12 * scale); // Scale text size
            profileBtn.setTextColor(0xFFFFFFFF);
            profileBtn.setBackgroundResource(R.drawable.profile_button_round);
            profileBtn.setAllCaps(false);

            profileBtn.setPadding(0, 0, 0, 0);
            profileBtn.setMinWidth(0);
            profileBtn.setMinHeight(0);
            profileBtn.setMinimumWidth(0);
            profileBtn.setMinimumHeight(0);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                profileBtn.setStateListAnimator(null);
            }

            // Apply scale to button size
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(buttonSize, buttonSize);
            params.setMargins(0, 0, 0, margin);
            profileBtn.setLayoutParams(params);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                profileBtn.setTooltipText(profileName);
            }

            profileBtn.setOnTouchListener(new ProfileButtonTouchListener(profileName, profileBtn));

            profileButtonsContainer.addView(profileBtn);
        }
    }

    // Helper to get initials from profile name
    private String getInitials(String name) {
        if (name == null || name.isEmpty()) return "?";

        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            // Single word: take first 2 characters
            return name.substring(0, Math.min(2, name.length())).toUpperCase();
        } else {
            // Multiple words: take first letter of first and last word
            return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase();
        }
    }



    private Button createMenuButton(String text, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setTextSize(14);
        btn.setOnClickListener(listener);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 4, 0, 4);
        btn.setLayoutParams(params);

        return btn;
    }

    private void toggleExpanded() {
        isExpanded = !isExpanded;
        expandedMenu.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
        floatingBar.setVisibility(isExpanded ? View.GONE : View.VISIBLE);
    }

    private void startRecording() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint("e.g., Profile 1");
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0x88FFFFFF);
        input.setPadding(20, 20, 20, 20);
        input.setBackgroundResource(R.drawable.dialog_input_background); // ✅ Use drawable

        new CustomDialog.Builder(this)
                .setTitle("🎯 New Profile")
                .setMessage("Enter profile name:")
                .setView(input)
                .setPositiveButton("Start", () -> {
                    String profileName = input.getText().toString().trim();

                    if (!profileName.isEmpty()) {
                        recordingProfile = new ClickProfile(profileName);
                        isRecording = true;

                        // FIX: Only manipulate floatingBar if NOT in scattered mode
                        if (!isScatteredMode && floatingBar != null) {
                            // Make bar transparent
                            floatingBar.setAlpha(0.3f);
                            barParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                            windowManager.updateViewLayout(floatingBar, barParams);
                        }

                        // FIX: Hide scattered menu if in scattered mode
                        if (isScatteredMode && scatteredMenu != null) {
                            scatteredMenu.setVisibility(View.GONE);
                            isMenuVisible = false;
                        }

                        // Show dots container FIRST (bottom layer)
                        windowManager.addView(clickDotsContainer, dotsParams);

                        // Then stop button (top layer)
                        windowManager.addView(stopRecordButton, stopBtnParams);

                        // Listen for clicks
                        clickDotsContainer.setOnTouchListener(recordClickListener);
                        dotsParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                        windowManager.updateViewLayout(clickDotsContainer, dotsParams);

                        // FIX: Hide expanded menu only if exists (standard mode)
                        if (expandedMenu != null) {
                            expandedMenu.setVisibility(View.GONE);
                            isExpanded = false;
                        }

                        Toast.makeText(this, "Recording... Tap anywhere!", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Please enter a profile name", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void showDeleteDialog() {
        List<String> profileNames = profileManager.getProfileNames();

        if (profileNames.isEmpty()) {
            Toast.makeText(this, "No profiles to delete", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] names = profileNames.toArray(new String[0]);

        new CustomDialog.Builder(this)
                .setTitle("🗑️ Delete Profile")
                .setItems(names, (position, item) -> {
                    // Show confirmation dialog
                    new CustomDialog.Builder(this)
                            .setTitle("⚠️ Confirm Delete")
                            .setMessage("Delete profile '" + item + "'?")
                            .setPositiveButton("Delete", () -> {
                                profileManager.deleteProfile(item);

                                // Reload based on mode
                                if (isScatteredMode) {
                                    reloadScatteredButtons();
                                } else {
                                    loadProfileButtons();
                                }

                                Toast.makeText(this, "Deleted: " + item, Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .show();
    }

    private void showDelayDialogForDrag(float startX, float startY, float endX, float endY, long duration, List<ClickProfile.PathPoint> pathPoints) {
        // Create layout with two inputs
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(20, 20, 20, 20);

        TextView delayLabel = new TextView(this);
        delayLabel.setText("Delay before drag (ms):");
        delayLabel.setTextColor(0xFFB3E5FC);
        delayLabel.setTextSize(14);
        layout.addView(delayLabel);

        EditText delayInput = new EditText(this);
        delayInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        delayInput.setText("1000");
        delayInput.setSelection(delayInput.getText().length());
        delayInput.setTextColor(0xFFFFFFFF);
        delayInput.setHintTextColor(0x88FFFFFF);
        delayInput.setPadding(20, 20, 20, 20);
        delayInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams delayParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        delayParams.setMargins(0, 8, 0, 16);
        delayInput.setLayoutParams(delayParams);
        layout.addView(delayInput);

        TextView durationLabel = new TextView(this);
        durationLabel.setText("Drag duration (ms):");
        durationLabel.setTextColor(0xFFB3E5FC);
        durationLabel.setTextSize(14);
        layout.addView(durationLabel);

        EditText durationInput = new EditText(this);
        durationInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        durationInput.setText(String.valueOf(duration)); // ✅ Default to recorded duration
        durationInput.setSelection(durationInput.getText().length());
        durationInput.setTextColor(0xFFFFFFFF);
        durationInput.setHintTextColor(0x88FFFFFF);
        durationInput.setPadding(20, 20, 20, 20);
        durationInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams durationParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        durationParams.setMargins(0, 8, 0, 0);
        durationInput.setLayoutParams(durationParams);
        layout.addView(durationInput);

        // Get the CORRECT number before adding to profile
        int actionNumber = recordingProfile.actions.size() + 1;

        // ✅ NEW: Create a copy of path points for modification
        List<ClickProfile.PathPoint> finalPathPoints = new ArrayList<>(pathPoints);

        new CustomDialog.Builder(this)
                .setTitle("👆 Drag Recorded")
                .setMessage("Recorded path with " + pathPoints.size() + " points")
                .setView(layout)
                .setPositiveButton("Save", () -> {
                    try {
                        long delay = Long.parseLong(delayInput.getText().toString());
                        long newDuration = Long.parseLong(durationInput.getText().toString());

                        // Add drag to profile with full path
                        recordingProfile.addDrag(startX, startY, endX, endY, delay, newDuration, finalPathPoints);

                        // Show permanent drag trace with curved path
                        DragTraceView traceView = new DragTraceView(this, finalPathPoints, actionNumber);
                        clickDotsContainer.addView(traceView);
                        clickDots.add(null); // Placeholder for drag in list

                        Toast.makeText(this, "Drag " + actionNumber + " recorded (" + finalPathPoints.size() + " points)", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid input values", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Straighten", () -> {
                    // ✅ NEW: Simplify to straight line
                    finalPathPoints.clear();
                    finalPathPoints.add(new ClickProfile.PathPoint(startX, startY, 0));
                    finalPathPoints.add(new ClickProfile.PathPoint(endX, endY, duration));

                    try {
                        long delay = Long.parseLong(delayInput.getText().toString());
                        long newDuration = Long.parseLong(durationInput.getText().toString());

                        // Add drag with straight line
                        recordingProfile.addDrag(startX, startY, endX, endY, delay, newDuration, finalPathPoints);

                        // Show permanent drag trace with straight line
                        DragTraceView traceView = new DragTraceView(this, finalPathPoints, actionNumber);
                        clickDotsContainer.addView(traceView);
                        clickDots.add(null);

                        Toast.makeText(this, "Drag " + actionNumber + " saved as straight line", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid input values", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", () -> {
                    Toast.makeText(this, "Drag cancelled", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private View.OnTouchListener recordClickListener = new View.OnTouchListener() {
        private float downX, downY;
        private long downTime;
        private boolean isDragging = false;
        private View tempDotView; // ✅ FIXED: Store the view, not ImageView
        private DragTraceView tempTrace;
        private List<ClickProfile.PathPoint> currentDragPath;

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            if (!isRecording) return false;

            float x = event.getRawX();
            float y = event.getRawY();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = x;
                    downY = y;
                    downTime = System.currentTimeMillis();
                    isDragging = false;
                    currentDragPath = new ArrayList<>();
                    currentDragPath.add(new ClickProfile.PathPoint(x, y, 0));

                    // Show temporary dot with CORRECT number
                    tempDotView = showTempDotView(x, y, recordingProfile.actions.size() + 1);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(x - downX);
                    float deltaY = Math.abs(y - downY);

                    if (deltaX > 30 || deltaY > 30) {
                        isDragging = true;

                        // Record path point
                        long elapsed = System.currentTimeMillis() - downTime;
                        currentDragPath.add(new ClickProfile.PathPoint(x, y, elapsed));

                        // Remove temp dot and show drag trace
                        if (tempDotView != null) {
                            clickDotsContainer.removeView(tempDotView);
                            tempDotView = null;
                        }

                        // Update drag trace with full path
                        if (tempTrace != null) {
                            clickDotsContainer.removeView(tempTrace);
                        }
                        tempTrace = new DragTraceView(FloatingView.this, currentDragPath, recordingProfile.actions.size() + 1);
                        clickDotsContainer.addView(tempTrace);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    long duration = System.currentTimeMillis() - downTime;

                    if (isDragging) {
                        // Add final point
                        currentDragPath.add(new ClickProfile.PathPoint(x, y, duration));

                        // It's a drag - show delay dialog for drag
                        showDelayDialogForDrag(downX, downY, x, y, duration, currentDragPath);
                    } else {
                        // It's a click - show delay dialog for click
                        showDelayDialogForClick(downX, downY, tempDotView);
                    }

                    // Clean up temp trace
                    if (tempTrace != null) {
                        clickDotsContainer.removeView(tempTrace);
                        tempTrace = null;
                    }

                    return true;
            }
            return false;
        }
    };

    private View showTempDotView(float x, float y, int number) {
        View dotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
        TextView dotNumber = dotView.findViewById(R.id.dotNumber);
        dotNumber.setText(String.valueOf(number));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(60, 60);
        params.leftMargin = (int) x - 30;
        params.topMargin = (int) y - 30;
        clickDotsContainer.addView(dotView, params);

        return dotView;
    }


    private ImageView showTempDot(float x, float y, int number) {
        View dotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
        ImageView dot = dotView.findViewById(R.id.dotImage);
        TextView dotNumber = dotView.findViewById(R.id.dotNumber);
        dotNumber.setText(String.valueOf(number));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(60, 60);
        params.leftMargin = (int) x - 30;
        params.topMargin = (int) y - 30;
        clickDotsContainer.addView(dotView, params);

        return dot;
    }

    private ImageView showRedDot(float x, float y) {
        // Use profile actions size for consistent numbering
        int clickNumber = recordingProfile.actions.size();

        View dotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
        ImageView dot = dotView.findViewById(R.id.dotImage);
        TextView dotNumber = dotView.findViewById(R.id.dotNumber);

        // Set the number
        dotNumber.setText(String.valueOf(clickNumber));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(60, 60);
        params.leftMargin = (int) x - 30;
        params.topMargin = (int) y - 30;
        clickDotsContainer.addView(dotView, params);
        clickDots.add(dot);

        // Make dot DRAGGABLE
        dotView.setOnTouchListener(new DotDragListener(dotView));

        return dot;
    }

    private void showDelayDialogForClick(float x, float y, View tempDotView) {
        // Get the CORRECT number before adding to profile
        int actionNumber = recordingProfile.actions.size() + 1;

        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText("1000");
        input.setSelection(input.getText().length());
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0x88FFFFFF);
        input.setPadding(20, 20, 20, 20);
        input.setBackgroundResource(R.drawable.dialog_input_background);

        new CustomDialog.Builder(this)
                .setTitle("⏱️ Click Delay")
                .setMessage("Delay before this click (ms):")
                .setView(input)
                .setPositiveButton("OK", () -> {
                    try {
                        long delay = Long.parseLong(input.getText().toString());

                        // Get final position after potential dragging
                        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) tempDotView.getLayoutParams();
                        float finalX = params.leftMargin + 30; // Center of dot
                        float finalY = params.topMargin + 30;

                        // ✅ CRITICAL: Add as CLICK to profile
                        recordingProfile.addClick(finalX, finalY, delay);

                        // Keep the dot displayed (it's already there)
                        ImageView dot = tempDotView.findViewById(R.id.dotImage);
                        clickDots.add(dot);

                        // Make the confirmed dot draggable
                        tempDotView.setOnTouchListener(new DotDragListener(tempDotView));

                        Toast.makeText(this, "Click " + actionNumber + " recorded", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid delay value", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", () -> {
                    // REMOVE the temp dot if cancelled
                    clickDotsContainer.removeView(tempDotView);
                    Toast.makeText(this, "Click cancelled", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    // Drag listener for red dots
    private class DotDragListener implements View.OnTouchListener {
        private View dotView; // The whole numbered_dot layout
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        public DotDragListener(View dotView) {
            this.dotView = dotView;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) dotView.getLayoutParams();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.leftMargin;
                    initialY = params.topMargin;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    isDragging = true;
                    params.leftMargin = initialX + (int) (event.getRawX() - initialTouchX);
                    params.topMargin = initialY + (int) (event.getRawY() - initialTouchY);
                    dotView.setLayoutParams(params);
                    return true;

                case MotionEvent.ACTION_UP:
                    return true;
            }
            return false;
        }
    }

    private class StopButtonDragListener implements View.OnTouchListener {
        private WindowManager.LayoutParams params;
        private View viewToUpdate;
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        public StopButtonDragListener(WindowManager.LayoutParams params, View viewToUpdate) {
            this.params = params;
            this.viewToUpdate = viewToUpdate;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.x;
                    initialY = params.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 15 || deltaY > 15) {
                        isDragging = true;
                    }

                    if (isDragging) {
                        // FIX: Correct coordinate calculation
                        params.x = initialX + (int) (event.getRawX() - initialTouchX);
                        params.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(viewToUpdate, params);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (isDragging) {
                        isDragging = false;
                        return true;
                    } else {
                        stopRecording();
                        return true;
                    }
            }
            return false;
        }
    }



    private void stopRecording() {
        if (!isRecording) return;

        isRecording = false;

        // Save profile
        profileManager.saveProfile(recordingProfile.name, recordingProfile);

        // Remove recording views FIRST
        if (stopRecordButton.getParent() != null) {
            windowManager.removeView(stopRecordButton);
        }

        if (clickDotsContainer.getParent() != null) {
            windowManager.removeView(clickDotsContainer);
        }

        // Clear dots
        clickDotsContainer.removeAllViews();
        clickDots.clear();

        // Restore UI based on mode
        if (isScatteredMode) {
            // Reload scattered buttons
            reloadScatteredButtons();

            Toast.makeText(this,
                    "Profile saved: " + recordingProfile.name + " (" + recordingProfile.getClickCount() + " clicks)",
                    Toast.LENGTH_LONG).show();
        } else {
            // Restore bar to normal state
            floatingBar.setAlpha(1.0f); // Full opacity
            floatingBar.setVisibility(View.VISIBLE); // Make sure it's visible
            barParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; // Normal flags
            windowManager.updateViewLayout(floatingBar, barParams);

            // Make sure expanded menu is hidden
            expandedMenu.setVisibility(View.GONE);
            isExpanded = false;

            // Reload profiles
            loadProfileButtons();

            Toast.makeText(this,
                    "Profile saved: " + recordingProfile.name + " (" + recordingProfile.getClickCount() + " clicks)",
                    Toast.LENGTH_LONG).show();
        }
    }




    private void playProfile(String profileName) {
        Intent intent = new Intent(this, ClickService.class);
        intent.setAction(ClickService.ACTION_PLAY_PROFILE);
        intent.putExtra(ClickService.EXTRA_PROFILE_NAME, profileName);
        startService(intent);
        Toast.makeText(this, "Playing: " + profileName, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        // Mark as not running
        isRunning = false;

        // ✅ Stop edit mode if active
        if (isEditingProfile) {
            cleanupEditMode();
        }

        // Stop recording if active
        if (isRecording) {
            isRecording = false;
        }

        // ✅ Clean up sticky preview dots
        hideProfileDotsSticky();

        // Clean up scattered mode
        if (isScatteredMode) {
            for (ScatteredButton btn : scatteredButtons) {
                btn.hide();
            }
            if (menuButton != null) {
                menuButton.hide();
            }
            if (scatteredMenu != null && scatteredMenu.getParent() != null) {
                try {
                    windowManager.removeView(scatteredMenu);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        // Remove all views safely
        try {
            if (floatingBar != null && floatingBar.getParent() != null) {
                windowManager.removeView(floatingBar);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            if (expandedMenu != null && expandedMenu.getParent() != null) {
                windowManager.removeView(expandedMenu);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            if (stopRecordButton != null && stopRecordButton.getParent() != null) {
                windowManager.removeView(stopRecordButton);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            if (clickDotsContainer != null && clickDotsContainer.getParent() != null) {
                windowManager.removeView(clickDotsContainer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Clear dots
        if (clickDots != null) {
            clickDots.clear();
        }

        // Remove any preview dots from ProfileButtonTouchListener
        // (in case they're still showing)
        if (clickDotsContainer != null) {
            clickDotsContainer.removeAllViews();
        }

        Log.d("FloatingView", "Service destroyed and cleaned up");
    }

    private void showSettingsDialog() {
        List<String> profileNames = profileManager.getProfileNames();

        if (profileNames.isEmpty()) {
            Toast.makeText(this, "No profiles to edit", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] names = profileNames.toArray(new String[0]);

        new CustomDialog.Builder(this)
                .setTitle("✏️ Select Profile to Edit")
                .setItems(names, (position, item) -> {
                    showProfileActionDialog(item);
                })
                .show();
    }


    private void showProfileActionDialog(String profileName) {
        ClickProfile profile = profileManager.loadProfile(profileName);
        int clickCount = (profile != null) ? profile.getClickCount() : 0;

        String[] options = {
                "✏️ Edit Clicks (" + clickCount + ")",
                "📝 Rename Profile",
                "🔄 Re-record",
                "🗑️ Delete"
        };

        new CustomDialog.Builder(this)
                .setTitle(profileName)
                .setItems(options, (position, item) -> {
                    switch (position) {
                        case 0: // Edit Clicks
                            editProfile(profileName);
                            break;
                        case 1: // Rename
                            renameProfile(profileName);
                            break;
                        case 2: // Re-record
                            rerecordProfile(profileName);
                            break;
                        case 3: // Delete
                            confirmDeleteProfile(profileName);
                            break;
                    }
                })
                .show();
    }

    private void rerecordProfile(String profileName) {
        new CustomDialog.Builder(this)
                .setTitle("🔄 Re-record Profile")
                .setMessage("This will delete all existing clicks and start recording fresh. Continue?")
                .setPositiveButton("Re-record", () -> {
                    // Delete old profile and start recording with same name
                    profileManager.deleteProfile(profileName);

                    recordingProfile = new ClickProfile(profileName);
                    isRecording = true;

                    // FIX: Only manipulate floatingBar if NOT in scattered mode
                    if (!isScatteredMode && floatingBar != null) {
                        // Make bar transparent
                        floatingBar.setAlpha(0.3f);
                        barParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                        windowManager.updateViewLayout(floatingBar, barParams);
                    }

                    // FIX: Hide scattered menu if in scattered mode
                    if (isScatteredMode && scatteredMenu != null) {
                        scatteredMenu.setVisibility(View.GONE);
                        isMenuVisible = false;
                    }

                    // Show dots container FIRST (bottom layer)
                    windowManager.addView(clickDotsContainer, dotsParams);

                    // Then stop button (top layer)
                    windowManager.addView(stopRecordButton, stopBtnParams);

                    // Listen for clicks
                    clickDotsContainer.setOnTouchListener(recordClickListener);
                    dotsParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
                    windowManager.updateViewLayout(clickDotsContainer, dotsParams);

                    Toast.makeText(this, "Re-recording: " + profileName, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void confirmDeleteProfile(String profileName) {
        new CustomDialog.Builder(this)
                .setTitle("⚠️ Confirm Delete")
                .setMessage("Delete profile '" + profileName + "'?")
                .setPositiveButton("Delete", () -> {
                    profileManager.deleteProfile(profileName);

                    // Reload based on mode
                    if (isScatteredMode) {
                        reloadScatteredButtons();
                    } else {
                        loadProfileButtons();
                    }

                    Toast.makeText(this, "Deleted: " + profileName, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editProfile(String profileName) {
        ClickProfile profile = profileManager.loadProfile(profileName);
        if (profile == null || profile.actions.isEmpty()) {
            Toast.makeText(this, "Profile not found or empty", Toast.LENGTH_SHORT).show();
            return;
        }

        // Enter edit mode
        isEditingProfile = true;
        editingProfile = new ClickProfile(profileName);

        // ✅ FIXED: Copy all actions preserving their type
        for (ClickProfile.ClickAction action : profile.actions) {
            if (action.type == ClickProfile.ClickAction.TYPE_CLICK) {
                editingProfile.addClick(action.x, action.y, action.delayMs);
            } else if (action.type == ClickProfile.ClickAction.TYPE_DRAG) {
                // Copy drag with all its data
                editingProfile.addDrag(action.x, action.y, action.endX, action.endY,
                        action.delayMs, action.durationMs, action.pathPoints);
            }
        }

        // Hide UI based on mode
        if (!isScatteredMode && floatingBar != null) {
            floatingBar.setAlpha(0.3f);
            barParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            windowManager.updateViewLayout(floatingBar, barParams);
        }

        if (isScatteredMode && scatteredMenu != null) {
            scatteredMenu.setVisibility(View.GONE);
            isMenuVisible = false;
        }

        // ✅ FIX: Make dots container TOUCHABLE for edit mode
        dotsParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; // Remove NOT_TOUCHABLE flag

        // Show dots container (bottom layer)
        windowManager.addView(clickDotsContainer, dotsParams);

        // Show done button (top layer)
        windowManager.addView(doneEditButton, doneEditParams);

        // Create editable dots and drag traces
        showEditableDots();

        Toast.makeText(this, "Editing: " + profileName + " - Tap dots/drags to edit", Toast.LENGTH_LONG).show();
    }

    private void showEditableDots() {
        editableDots.clear();

        int actionNumber = 1;
        for (int i = 0; i < editingProfile.actions.size(); i++) {
            ClickProfile.ClickAction action = editingProfile.actions.get(i);

            if (action.type == ClickProfile.ClickAction.TYPE_CLICK) {
                // Show numbered dot for click
                View dotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
                TextView dotNumber = dotView.findViewById(R.id.dotNumber);
                dotNumber.setText(String.valueOf(actionNumber));

                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(60, 60);
                params.leftMargin = (int) action.x - 30;
                params.topMargin = (int) action.y - 30;

                clickDotsContainer.addView(dotView, params);

                EditableDot editableDot = new EditableDot(dotView, action, i);
                editableDots.add(editableDot);

                // ✅ FIXED: Make dot interactive - click to edit delay, drag to reposition
                dotView.setOnTouchListener(new EditDotTouchListener(editableDot));

            } else if (action.type == ClickProfile.ClickAction.TYPE_DRAG) {
                // Check if it's a straight drag (only 2 points)
                boolean isStraightDrag = action.pathPoints != null && action.pathPoints.size() == 2;

                if (isStraightDrag) {
                    // ✅ NEW: For straight drags, show editable start and end dots
                    showEditableStraightDrag(action, i, actionNumber);
                } else {
                    // For curved drags, show trace (tap to edit timing only)
                    DragTraceView traceView = new DragTraceView(this, action.pathPoints, actionNumber);
                    clickDotsContainer.addView(traceView);

                    EditableDot editableDot = new EditableDot(traceView, action, i);
                    editableDots.add(editableDot);

                    // Make trace clickable to edit delay/duration
                    traceView.setOnClickListener(v -> showEditDragDialog(editableDot));
                }
            }

            actionNumber++;
        }
    }

    private void showEditableStraightDrag(ClickProfile.ClickAction action, int actionIndex, int actionNumber) {
        // ✅ NEW: Create line view to show connection
        StraightDragLineView lineView = new StraightDragLineView(
                this,
                action.x, action.y,
                action.endX, action.endY,
                actionNumber
        );
        clickDotsContainer.addView(lineView);

        // Start point dot (on top of line)
        View startDotView = LayoutInflater.from(this).inflate(R.layout.numbered_dot, null);
        TextView startNumber = startDotView.findViewById(R.id.dotNumber);
        startNumber.setText(String.valueOf(actionNumber));

        FrameLayout.LayoutParams startParams = new FrameLayout.LayoutParams(60, 60);
        startParams.leftMargin = (int) action.x - 30;
        startParams.topMargin = (int) action.y - 30;
        clickDotsContainer.addView(startDotView, startParams);

        // End point dot (smaller, different color indicator)
        View endDotView = new View(this);
        endDotView.setBackgroundResource(R.drawable.red_dot);
        endDotView.setAlpha(0.6f);

        FrameLayout.LayoutParams endParams = new FrameLayout.LayoutParams(40, 40);
        endParams.leftMargin = (int) action.endX - 20;
        endParams.topMargin = (int) action.endY - 20;
        clickDotsContainer.addView(endDotView, endParams);

        // Store reference for saving
        EditableStraightDrag editableDrag = new EditableStraightDrag(
                lineView, startDotView, endDotView, action, actionIndex
        );

        // Make start dot draggable and clickable
        startDotView.setOnTouchListener(new EditStraightDragStartListener(editableDrag, lineView));

        // Make end dot draggable
        endDotView.setOnTouchListener(new EditStraightDragEndListener(editableDrag, lineView));
    }

    private void showEditDragDialog(EditableDot editableDot) {
        ClickProfile.ClickAction action = editableDot.action;

        // Create layout with three inputs
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(20, 20, 20, 20);

        // Delay input
        TextView delayLabel = new TextView(this);
        delayLabel.setText("Delay before drag (ms):");
        delayLabel.setTextColor(0xFFB3E5FC);
        delayLabel.setTextSize(14);
        layout.addView(delayLabel);

        EditText delayInput = new EditText(this);
        delayInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        delayInput.setText(String.valueOf(action.delayMs));
        delayInput.setSelection(delayInput.getText().length());
        delayInput.setTextColor(0xFFFFFFFF);
        delayInput.setHintTextColor(0x88FFFFFF);
        delayInput.setPadding(20, 20, 20, 20);
        delayInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams delayParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        delayParams.setMargins(0, 8, 0, 16);
        delayInput.setLayoutParams(delayParams);
        layout.addView(delayInput);

        // Duration input
        TextView durationLabel = new TextView(this);
        durationLabel.setText("Drag duration (ms):");
        durationLabel.setTextColor(0xFFB3E5FC);
        durationLabel.setTextSize(14);
        layout.addView(durationLabel);

        EditText durationInput = new EditText(this);
        durationInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        durationInput.setText(String.valueOf(action.durationMs));
        durationInput.setSelection(durationInput.getText().length());
        durationInput.setTextColor(0xFFFFFFFF);
        durationInput.setHintTextColor(0x88FFFFFF);
        durationInput.setPadding(20, 20, 20, 20);
        durationInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams durationParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        durationParams.setMargins(0, 8, 0, 0);
        durationInput.setLayoutParams(durationParams);
        layout.addView(durationInput);

        String pathInfo = action.pathPoints != null
                ? action.pathPoints.size() + " path points"
                : "straight line";

        new CustomDialog.Builder(this)
                .setTitle("⏱️ Edit Drag")
                .setMessage("Drag info: " + pathInfo)
                .setView(layout)
                .setPositiveButton("Update", () -> {
                    try {
                        long delay = Long.parseLong(delayInput.getText().toString());
                        long duration = Long.parseLong(durationInput.getText().toString());

                        editableDot.action.delayMs = delay;
                        editableDot.action.durationMs = duration;

                        Toast.makeText(this, "Drag updated", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid values", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Delete", () -> {
                    // Show confirmation
                    new CustomDialog.Builder(this)
                            .setTitle("⚠️ Delete Drag?")
                            .setMessage("Remove this drag action?")
                            .setPositiveButton("Delete", () -> {
                                // Remove this drag
                                clickDotsContainer.removeView(editableDot.dotView);
                                editableDots.remove(editableDot);
                                editingProfile.actions.remove(editableDot.actionIndex);

                                // Refresh display with updated numbers
                                clickDotsContainer.removeAllViews();
                                editableDots.clear();
                                showEditableDots();

                                Toast.makeText(this, "Drag removed", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveEditedProfile() {
        if (!isEditingProfile) return;

        // Update actions with new data
        for (EditableDot editableDot : editableDots) {
            ClickProfile.ClickAction action = editableDot.action;

            if (action.type == ClickProfile.ClickAction.TYPE_CLICK) {
                // Update click position
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) editableDot.dotView.getLayoutParams();
                action.x = params.leftMargin + 30; // Center of dot
                action.y = params.topMargin + 30;
            }
            // For drags, position doesn't change (could be enhanced later)
            // Delay and duration are already updated in showEditDragDialog
        }

        // Save updated profile
        profileManager.saveProfile(editingProfile.name, editingProfile);

        // Clean up edit mode
        cleanupEditMode();

        Toast.makeText(this, "Profile updated: " + editingProfile.name, Toast.LENGTH_SHORT).show();
    }

    private void cancelEditProfile() {
        if (!isEditingProfile) return;

        cleanupEditMode();
        Toast.makeText(this, "Edit cancelled", Toast.LENGTH_SHORT).show();
    }

    private void cleanupEditMode() {
        isEditingProfile = false;

        // Remove done button
        if (doneEditButton != null && doneEditButton.getParent() != null) {
            try {
                windowManager.removeView(doneEditButton);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // Remove dots container
        if (clickDotsContainer != null && clickDotsContainer.getParent() != null) {
            try {
                windowManager.removeView(clickDotsContainer);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        clickDotsContainer.removeAllViews();
        editableDots.clear();

        // ✅ FIX: Reset dots container flags
        dotsParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;

        // Restore UI based on mode
        if (isScatteredMode) {
            reloadScatteredButtons();
        } else if (floatingBar != null) {
            floatingBar.setAlpha(1.0f);
            floatingBar.setVisibility(View.VISIBLE);
            barParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            windowManager.updateViewLayout(floatingBar, barParams);

            if (expandedMenu != null) {
                expandedMenu.setVisibility(View.GONE);
                isExpanded = false;
            }

            loadProfileButtons();
        }
    }

    private void showEditClickDelayDialog(EditableDot editableDot) {
        // ✅ For clicks only
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(editableDot.action.delayMs));
        input.setSelection(input.getText().length());
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0x88FFFFFF);
        input.setPadding(20, 20, 20, 20);
        input.setBackgroundResource(R.drawable.dialog_input_background);

        new CustomDialog.Builder(this)
                .setTitle("⏱️ Edit Click Delay")
                .setMessage("Delay before this click (ms):")
                .setView(input)
                .setPositiveButton("Update", () -> {
                    try {
                        long delay = Long.parseLong(input.getText().toString());
                        editableDot.action.delayMs = delay;
                        Toast.makeText(this, "Delay updated to " + delay + "ms", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid delay value", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Delete", () -> {
                    new CustomDialog.Builder(this)
                            .setTitle("⚠️ Delete Click?")
                            .setMessage("Remove this click point?")
                            .setPositiveButton("Delete", () -> {
                                clickDotsContainer.removeView(editableDot.dotView);
                                editableDots.remove(editableDot);
                                editingProfile.actions.remove(editableDot.actionIndex);

                                // Refresh display
                                clickDotsContainer.removeAllViews();
                                editableDots.clear();
                                showEditableDots();

                                Toast.makeText(this, "Click removed", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renameProfile(String oldName) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(oldName);
        input.setSelection(input.getText().length());
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0x88FFFFFF);
        input.setPadding(20, 20, 20, 20);
        input.setBackgroundColor(0x33FFFFFF);

        new CustomDialog.Builder(this)
                .setTitle("📝 Rename Profile")
                .setMessage("Enter new name:")
                .setView(input)
                .setPositiveButton("Rename", () -> {
                    String newName = input.getText().toString().trim();

                    if (newName.isEmpty()) {
                        Toast.makeText(this, "Name cannot be empty", Toast.LENGTH_SHORT).show();
                    } else if (newName.equals(oldName)) {
                        Toast.makeText(this, "Name unchanged", Toast.LENGTH_SHORT).show();
                    } else {
                        ClickProfile profile = profileManager.loadProfile(oldName);
                        if (profile != null) {
                            profile.name = newName;
                            profileManager.deleteProfile(oldName);
                            profileManager.saveProfile(newName, profile);

                            // Reload based on mode
                            if (isScatteredMode) {
                                reloadScatteredButtons();
                            } else {
                                loadProfileButtons();
                            }

                            Toast.makeText(this, "Renamed to " + newName, Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }



    private float[] getViewLocation(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new float[]{location[0] + view.getWidth() / 2f, location[1] + view.getHeight() / 2f};
    }

    private void showEditDragDialogForStraight(EditableStraightDrag editableDrag) {
        ClickProfile.ClickAction action = editableDrag.action;

        // Create layout with two inputs
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(20, 20, 20, 20);

        // Delay input
        TextView delayLabel = new TextView(this);
        delayLabel.setText("Delay before drag (ms):");
        delayLabel.setTextColor(0xFFB3E5FC);
        delayLabel.setTextSize(14);
        layout.addView(delayLabel);

        EditText delayInput = new EditText(this);
        delayInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        delayInput.setText(String.valueOf(action.delayMs));
        delayInput.setSelection(delayInput.getText().length());
        delayInput.setTextColor(0xFFFFFFFF);
        delayInput.setHintTextColor(0x88FFFFFF);
        delayInput.setPadding(20, 20, 20, 20);
        delayInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams delayParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        delayParams.setMargins(0, 8, 0, 16);
        delayInput.setLayoutParams(delayParams);
        layout.addView(delayInput);

        // Duration input
        TextView durationLabel = new TextView(this);
        durationLabel.setText("Drag duration (ms):");
        durationLabel.setTextColor(0xFFB3E5FC);
        durationLabel.setTextSize(14);
        layout.addView(durationLabel);

        EditText durationInput = new EditText(this);
        durationInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        durationInput.setText(String.valueOf(action.durationMs));
        durationInput.setSelection(durationInput.getText().length());
        durationInput.setTextColor(0xFFFFFFFF);
        durationInput.setHintTextColor(0x88FFFFFF);
        durationInput.setPadding(20, 20, 20, 20);
        durationInput.setBackgroundResource(R.drawable.dialog_input_background);
        LinearLayout.LayoutParams durationParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        durationParams.setMargins(0, 8, 0, 0);
        durationInput.setLayoutParams(durationParams);
        layout.addView(durationInput);

        new CustomDialog.Builder(this)
                .setTitle("⏱️ Edit Straight Drag")
                .setMessage("Drag endpoints to reposition")
                .setView(layout)
                .setPositiveButton("Update", () -> {
                    try {
                        long delay = Long.parseLong(delayInput.getText().toString());
                        long duration = Long.parseLong(durationInput.getText().toString());

                        action.delayMs = delay;
                        action.durationMs = duration;

                        Toast.makeText(this, "Drag updated", Toast.LENGTH_SHORT).show();
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Invalid values", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("Delete", () -> {
                    new CustomDialog.Builder(this)
                            .setTitle("⚠️ Delete Drag?")
                            .setMessage("Remove this drag action?")
                            .setPositiveButton("Delete", () -> {
                                clickDotsContainer.removeView(editableDrag.container);
                                clickDotsContainer.removeView(editableDrag.startDotView);
                                clickDotsContainer.removeView(editableDrag.endDotView);
                                editingProfile.actions.remove(editableDrag.actionIndex);

                                // Refresh display
                                clickDotsContainer.removeAllViews();
                                editableDots.clear();
                                showEditableDots();

                                Toast.makeText(this, "Drag removed", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }



    private class ProfileButtonTouchListener implements View.OnTouchListener {
        private String profileName;
        private View button;
        private Handler longPressHandler = new Handler();
        private boolean isLongPressActive = false;
        private boolean isDraggingPanel = false;
        private boolean longPressTriggered = false; // ✅ NEW: Track if long press was triggered

        // For drag
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;

        private Runnable longPressRunnable = new Runnable() {
            @Override
            public void run() {
                // ✅ Long press detected - show sticky dots
                isLongPressActive = true;
                longPressTriggered = true; // ✅ Mark that long press was triggered
                showProfileDotsSticky(profileName);
            }
        };

        public ProfileButtonTouchListener(String profileName, View button) {
            this.profileName = profileName;
            this.button = button;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    // Initialize drag variables
                    initialX = barParams.x;
                    initialY = barParams.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDraggingPanel = false;
                    isLongPressActive = false;
                    longPressTriggered = false; // ✅ Reset

                    // ✅ Start long press timer (500ms)
                    longPressHandler.postDelayed(longPressRunnable, 500);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    // If moved, it's a drag
                    if (deltaX > 10 || deltaY > 10) {
                        isDraggingPanel = true;

                        // ✅ Only cancel long press if it hasn't triggered yet
                        if (!longPressTriggered) {
                            longPressHandler.removeCallbacks(longPressRunnable);
                        }
                        // ✅ If long press already triggered, keep dots visible while dragging

                        // Update bar position
                        barParams.x = initialX + (int) (initialTouchX - event.getRawX());
                        barParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(floatingBar, barParams);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    // ✅ Cancel long press timer
                    longPressHandler.removeCallbacks(longPressRunnable);

                    // ✅ Hide dots only on release
                    if (isLongPressActive || longPressTriggered) {
                        hideProfileDotsSticky();
                        isLongPressActive = false;
                        longPressTriggered = false;
                    }

                    // If not dragging and not long press, it's a click - play profile
                    if (!isDraggingPanel && !longPressTriggered) {
                        playProfile(profileName);
                        Toast.makeText(FloatingView.this, "Playing: " + profileName, Toast.LENGTH_SHORT).show();
                    }

                    isDraggingPanel = false;
                    return true;
            }
            return false;
        }
    }

    // ✅ NEW: Simple panel drag listener
    private class PanelDragListener implements View.OnTouchListener {
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = barParams.x;
                    initialY = barParams.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return false; // Let children handle if they want

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 10 || deltaY > 10) {
                        isDragging = true;
                    }

                    if (isDragging) {
                        barParams.x = initialX + (int) (initialTouchX - event.getRawX());
                        barParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(floatingBar, barParams);
                        return true; // Consume move events while dragging
                    }
                    return false;

                case MotionEvent.ACTION_UP:
                    if (isDragging) {
                        isDragging = false;
                        return true; // Consume to prevent click
                    }
                    return false; // Allow click
            }
            return false;
        }
    }

    // ✅ Touch listener for editable dots (click to edit delay, drag to move)
    private class EditDotTouchListener implements View.OnTouchListener {
        private EditableDot editableDot;
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        EditDotTouchListener(EditableDot editableDot) {
            this.editableDot = editableDot;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) editableDot.dotView.getLayoutParams();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    Log.d("FloatingView", "Click dot touched! ACTION_DOWN");
                    initialX = params.leftMargin;
                    initialY = params.topMargin;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 10 || deltaY > 10) {
                        isDragging = true;
                        Log.d("FloatingView", "Dragging click dot...");
                    }

                    if (isDragging) {
                        params.leftMargin = initialX + (int) (event.getRawX() - initialTouchX);
                        params.topMargin = initialY + (int) (event.getRawY() - initialTouchY);
                        editableDot.dotView.setLayoutParams(params);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (!isDragging) {
                        // It's a click - show delay dialog for CLICKS ONLY
                        Log.d("FloatingView", "Click dot tapped! Opening click delay dialog");
                        showEditClickDelayDialog(editableDot); // ✅ FIXED: Use correct method name
                    } else {
                        // Update position in action
                        editableDot.action.x = params.leftMargin + 30;
                        editableDot.action.y = params.topMargin + 30;
                        Log.d("FloatingView", "Click position updated: " + editableDot.action.x + ", " + editableDot.action.y);
                        Toast.makeText(FloatingView.this, "Position updated", Toast.LENGTH_SHORT).show();
                    }
                    isDragging = false;
                    return true;
            }
            return false;
        }
    }

    // ✅ NEW: Button listener that supports both click and drag
    private class ButtonWithDragListener implements View.OnTouchListener {
        private View.OnClickListener clickListener;
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        public ButtonWithDragListener(View.OnClickListener clickListener) {
            this.clickListener = clickListener;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = barParams.x;
                    initialY = barParams.y;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 10 || deltaY > 10) {
                        isDragging = true;
                    }

                    if (isDragging) {
                        barParams.x = initialX + (int) (initialTouchX - event.getRawX());
                        barParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                        windowManager.updateViewLayout(floatingBar, barParams);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (!isDragging && clickListener != null) {
                        // It's a click
                        clickListener.onClick(v);
                    }
                    isDragging = false;
                    return true;
            }
            return false;
        }
    }

    // ✅ NEW: Editable dot with click action reference
    // ✅ Editable dot with click action reference
    private class EditableDot {
        View dotView;  // Changed from ImageView to View (the numbered_dot layout)
        ClickProfile.ClickAction action;
        int actionIndex;

        EditableDot(View dotView, ClickProfile.ClickAction action, int actionIndex) {
            this.dotView = dotView;
            this.action = action;
            this.actionIndex = actionIndex;
        }
    }

    // ✅ Editable straight drag with start and end points
    private class EditableStraightDrag {
        View container; // Now the line view
        View startDotView;
        View endDotView;
        ClickProfile.ClickAction action;
        int actionIndex;

        EditableStraightDrag(View container, View startDotView, View endDotView,
                             ClickProfile.ClickAction action, int actionIndex) {
            this.container = container;
            this.startDotView = startDotView;
            this.endDotView = endDotView;
            this.action = action;
            this.actionIndex = actionIndex;
        }
    }

    // ✅ Touch listener for drag start point
    private class EditStraightDragStartListener implements View.OnTouchListener {
        private EditableStraightDrag editableDrag;
        private StraightDragLineView lineView;
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;
        private boolean isDragging = false;

        EditStraightDragStartListener(EditableStraightDrag editableDrag, StraightDragLineView lineView) {
            this.editableDrag = editableDrag;
            this.lineView = lineView;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) editableDrag.startDotView.getLayoutParams();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.leftMargin;
                    initialY = params.topMargin;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    isDragging = false;
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float deltaX = Math.abs(event.getRawX() - initialTouchX);
                    float deltaY = Math.abs(event.getRawY() - initialTouchY);

                    if (deltaX > 10 || deltaY > 10) {
                        isDragging = true;
                    }

                    if (isDragging) {
                        params.leftMargin = initialX + (int) (event.getRawX() - initialTouchX);
                        params.topMargin = initialY + (int) (event.getRawY() - initialTouchY);
                        editableDrag.startDotView.setLayoutParams(params);

                        // ✅ Update line position
                        float newStartX = params.leftMargin + 30;
                        float newStartY = params.topMargin + 30;
                        lineView.updatePositions(newStartX, newStartY, editableDrag.action.endX, editableDrag.action.endY);
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (!isDragging) {
                        // It's a click - show edit dialog
                        showEditDragDialogForStraight(editableDrag);
                    } else {
                        // Update start position in action
                        editableDrag.action.x = params.leftMargin + 30;
                        editableDrag.action.y = params.topMargin + 30;

                        // Update path points
                        if (editableDrag.action.pathPoints != null && editableDrag.action.pathPoints.size() >= 1) {
                            editableDrag.action.pathPoints.get(0).x = editableDrag.action.x;
                            editableDrag.action.pathPoints.get(0).y = editableDrag.action.y;
                        }

                        Toast.makeText(FloatingView.this, "Drag start updated", Toast.LENGTH_SHORT).show();
                    }
                    isDragging = false;
                    return true;
            }
            return false;
        }
    }

    // ✅ Touch listener for drag end point
    private class EditStraightDragEndListener implements View.OnTouchListener {
        private EditableStraightDrag editableDrag;
        private StraightDragLineView lineView;
        private int initialX, initialY;
        private float initialTouchX, initialTouchY;

        EditStraightDragEndListener(EditableStraightDrag editableDrag, StraightDragLineView lineView) {
            this.editableDrag = editableDrag;
            this.lineView = lineView;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) editableDrag.endDotView.getLayoutParams();

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    initialX = params.leftMargin;
                    initialY = params.topMargin;
                    initialTouchX = event.getRawX();
                    initialTouchY = event.getRawY();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    params.leftMargin = initialX + (int) (event.getRawX() - initialTouchX);
                    params.topMargin = initialY + (int) (event.getRawY() - initialTouchY);
                    editableDrag.endDotView.setLayoutParams(params);

                    // ✅ Update line position
                    float newEndX = params.leftMargin + 20;
                    float newEndY = params.topMargin + 20;
                    lineView.updatePositions(editableDrag.action.x, editableDrag.action.y, newEndX, newEndY);
                    return true;

                case MotionEvent.ACTION_UP:
                    // Update end position in action
                    editableDrag.action.endX = params.leftMargin + 20;
                    editableDrag.action.endY = params.topMargin + 20;

                    // Update path points
                    if (editableDrag.action.pathPoints != null && editableDrag.action.pathPoints.size() >= 2) {
                        editableDrag.action.pathPoints.get(1).x = editableDrag.action.endX;
                        editableDrag.action.pathPoints.get(1).y = editableDrag.action.endY;
                    }

                    Toast.makeText(FloatingView.this, "Drag end updated", Toast.LENGTH_SHORT).show();
                    return true;
            }
            return false;
        }
    }

    // ✅ NEW: View to draw line and arrow for straight drags in edit mode
    private class StraightDragLineView extends View {
        private float startX, startY, endX, endY;
        private int number;
        private Paint linePaint;
        private Paint arrowPaint;
        private Path arrowPath;

        public StraightDragLineView(Context context, float startX, float startY, float endX, float endY, int number) {
            super(context);
            this.startX = startX;
            this.startY = startY;
            this.endX = endX;
            this.endY = endY;
            this.number = number;

            setWillNotDraw(false);

            // Line paint
            linePaint = new Paint();
            linePaint.setColor(0x88FF0000);
            linePaint.setStrokeWidth(6);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeCap(Paint.Cap.ROUND);
            linePaint.setAntiAlias(true);

            // Arrow paint
            arrowPaint = new Paint();
            arrowPaint.setColor(0x88FF0000);
            arrowPaint.setStyle(Paint.Style.FILL);
            arrowPaint.setAntiAlias(true);

            arrowPath = new Path();
        }

        public void updatePositions(float startX, float startY, float endX, float endY) {
            this.startX = startX;
            this.startY = startY;
            this.endX = endX;
            this.endY = endY;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            // Draw line from start to end
            canvas.drawLine(startX, startY, endX, endY, linePaint);

            // Calculate arrow angle
            double angle = Math.atan2(endY - startY, endX - startX);

            // Arrow head size
            float arrowSize = 25;

            // Calculate arrow points
            float arrowX1 = (float) (endX - arrowSize * Math.cos(angle - Math.PI / 6));
            float arrowY1 = (float) (endY - arrowSize * Math.sin(angle - Math.PI / 6));
            float arrowX2 = (float) (endX - arrowSize * Math.cos(angle + Math.PI / 6));
            float arrowY2 = (float) (endY - arrowSize * Math.sin(angle + Math.PI / 6));

            // Draw arrow head
            arrowPath.reset();
            arrowPath.moveTo(endX, endY);
            arrowPath.lineTo(arrowX1, arrowY1);
            arrowPath.lineTo(arrowX2, arrowY2);
            arrowPath.close();
            canvas.drawPath(arrowPath, arrowPaint);
        }
    }

}
