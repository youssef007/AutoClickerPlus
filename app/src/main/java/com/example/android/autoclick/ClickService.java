package com.example.android.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

public class ClickService extends AccessibilityService {
    public static final String ACTION_PLAY_PROFILE = "PLAY_PROFILE";
    public static final String EXTRA_PROFILE_NAME = "profile_name";

    private ProfileManager profileManager;
    private Handler handler = new Handler();

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        profileManager = new ProfileManager(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_PLAY_PROFILE.equals(intent.getAction())) {
            String profileName = intent.getStringExtra(EXTRA_PROFILE_NAME);
            if (profileName != null) {
                playProfile(profileName);
            }
        }
        return START_STICKY;
    }

    private void playProfile(String profileName) {
        ClickProfile profile = profileManager.loadProfile(profileName);
        if (profile != null && !profile.actions.isEmpty()) {
            Log.d("ClickService", "Playing " + profileName);

            long cumulativeDelay = 0;
            for (ClickProfile.ClickAction action : profile.actions) {
                cumulativeDelay += action.delayMs;
                final long delay = cumulativeDelay;

                // ✅ NEW: Handle both clicks and drags
                if (action.type == ClickProfile.ClickAction.TYPE_CLICK) {
                    final float x = action.x;
                    final float y = action.y;
                    handler.postDelayed(() -> performClick(x, y), delay);
                } else if (action.type == ClickProfile.ClickAction.TYPE_DRAG) {
                    final ClickProfile.ClickAction dragAction = action;
                    handler.postDelayed(() -> performDrag(dragAction), delay);
                }
            }
        }
    }

    private void performClick(float x, float y) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            GestureDescription.Builder gestureBuilder = new GestureDescription.Builder();
            Path path = new Path();
            path.moveTo(x, y);
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0, 10);
            gestureBuilder.addStroke(stroke);
            dispatchGesture(gestureBuilder.build(), null, null);

            Log.d("ClickService", "Click at (" + x + ", " + y + ")");
        }
    }

    // ✅ NEW: Perform drag gesture
    private void performDrag(ClickProfile.ClickAction action) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Path path = new Path();

            if (action.pathPoints != null && !action.pathPoints.isEmpty()) {
                // Use recorded path with all points
                ClickProfile.PathPoint firstPoint = action.pathPoints.get(0);
                path.moveTo(firstPoint.x, firstPoint.y);

                for (int i = 1; i < action.pathPoints.size(); i++) {
                    ClickProfile.PathPoint point = action.pathPoints.get(i);
                    path.lineTo(point.x, point.y);
                }

                Log.d("ClickService", "Drag with " + action.pathPoints.size() + " points, duration: " + action.durationMs + "ms");
            } else {
                // Fallback to straight line if no path points
                path.moveTo(action.x, action.y);
                path.lineTo(action.endX, action.endY);

                Log.d("ClickService", "Straight drag from (" + action.x + ", " + action.y + ") to (" + action.endX + ", " + action.endY + ")");
            }

            GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(
                    path,
                    0,
                    action.durationMs
            );

            GestureDescription.Builder gestureBuilder = new GestureDescription.Builder();
            gestureBuilder.addStroke(stroke);

            boolean success = dispatchGesture(gestureBuilder.build(), new GestureResultCallback() {
                @Override
                public void onCompleted(GestureDescription gestureDescription) {
                    super.onCompleted(gestureDescription);
                    Log.d("ClickService", "Drag completed successfully");
                }

                @Override
                public void onCancelled(GestureDescription gestureDescription) {
                    super.onCancelled(gestureDescription);
                    Log.e("ClickService", "Drag was cancelled");
                }
            }, null);

            if (!success) {
                Log.e("ClickService", "Failed to dispatch drag gesture");
            }
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
