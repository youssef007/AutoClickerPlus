package com.example.android.autoclick;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class ClickProfile implements Serializable {

    public String name;
    public List<ClickAction> actions = new ArrayList<>();

    public ClickProfile(String name) {
        this.name = name;
    }

    public void addClick(float x, float y, long delayMs) {
        actions.add(new ClickAction(ClickAction.TYPE_CLICK, x, y, delayMs));
    }

    // ✅ NEW: Add drag action with path
    public void addDrag(float startX, float startY, float endX, float endY, long delayMs, long durationMs, List<PathPoint> pathPoints) {
        actions.add(new ClickAction(startX, startY, endX, endY, delayMs, durationMs, pathPoints));
    }

    public int getClickCount() {
        return actions.size();
    }

    // ✅ NEW: Path point class
    public static class PathPoint implements Serializable {
        public float x, y;
        public long timestamp; // Relative to drag start

        public PathPoint(float x, float y, long timestamp) {
            this.x = x;
            this.y = y;
            this.timestamp = timestamp;
        }
    }

    public static class ClickAction implements Serializable {
        public static final int TYPE_CLICK = 0;
        public static final int TYPE_DRAG = 1;

        public int type;
        public float x, y; // For clicks, or drag start point
        public float endX, endY; // For drag end point
        public long delayMs; // Delay BEFORE this action
        public long durationMs; // Duration of drag in ms
        public List<PathPoint> pathPoints; // ✅ NEW: Full drag path

        // Constructor for click
        public ClickAction(int type, float x, float y, long delayMs) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.delayMs = delayMs;
            this.durationMs = 0;
            this.pathPoints = null;
        }

        // Constructor for drag with path
        public ClickAction(float startX, float startY, float endX, float endY, long delayMs, long durationMs, List<PathPoint> pathPoints) {
            this.type = TYPE_DRAG;
            this.x = startX;
            this.y = startY;
            this.endX = endX;
            this.endY = endY;
            this.delayMs = delayMs;
            this.durationMs = durationMs;
            this.pathPoints = pathPoints;
        }

        // ✅ NEW: Convert curved path to straight line
        public void straightenPath() {
            if (pathPoints != null && !pathPoints.isEmpty()) {
                // Keep only start and end points
                PathPoint start = pathPoints.get(0);
                PathPoint end = pathPoints.get(pathPoints.size() - 1);
                pathPoints.clear();
                pathPoints.add(start);
                pathPoints.add(end);
            }
        }
    }
}
