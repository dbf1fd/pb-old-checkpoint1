package com.yorur.rogmacro;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compiles sequential macro commands into timed, potentially overlapping touch strokes. */
final class GestureTimeline {
    static final class Touch {
        final long start;
        long end;
        final float x, y, endX, endY;

        Touch(long start, long end, float x, float y, float endX, float endY) {
            this.start = start;
            this.end = end;
            this.x = x;
            this.y = y;
            this.endX = endX;
            this.endY = endY;
        }

        float xAt(long time) { return x + (endX - x) * fraction(time); }
        float yAt(long time) {
            // Older Android injectors may omit stationary MOVE samples needed by continued strokes.
            // A subpixel path preserves a held touch while keeping continuation endpoints identical.
            float delta = (x == endX && y == endY) ? 0.2f : endY - y;
            return y + delta * fraction(time);
        }
        private float fraction(long time) {
            return Math.max(0f, Math.min(1f, (float) (time - start) / Math.max(1L, end - start)));
        }
    }

    final List<Touch> touches = new ArrayList<>();
    long duration;

    static GestureTimeline compile(TriggerProfile profile, int width, int height) {
        GestureTimeline result = new GestureTimeline();
        Map<String, Touch> held = new LinkedHashMap<>();
        long time = 0L;
        for (MacroStep step : profile.steps) {
            long duration = Math.max(1L, step.durationMs);
            if (duration > 60000L || time > 60000L) {
                throw new IllegalArgumentException("แต่ละรอบมาโครต้องไม่เกิน 60 วินาที");
            }
            if (step.type == MacroStep.Type.SLEEP) {
                time += duration;
                continue;
            }
            TargetPoint target = profile.findTarget(step.targetId);
            float x = coord(target.x * width + step.dx, width);
            float y = coord(target.y * height + step.dy, height);
            if (step.type == MacroStep.Type.UP) {
                Touch touch = held.remove(target.id);
                if (touch != null) {
                    touch.end = Math.max(touch.start + 1L, time);
                    time = Math.max(time, touch.end);
                }
            } else if (step.type == MacroStep.Type.DOWN) {
                if (!held.containsKey(target.id)) {
                    Touch touch = new Touch(time, -1L, x, y, x, y);
                    held.put(target.id, touch);
                    result.touches.add(touch);
                }
            } else {
                if (held.containsKey(target.id)) {
                    throw new IllegalArgumentException("ปล่อย UP ก่อน TAP / SWIPE ที่จุดเดียวกัน");
                }
                boolean move = step.type == MacroStep.Type.SWIPE || step.type == MacroStep.Type.MOVE_REL;
                float endX = move ? coord(target.x * width + step.endDx, width) : x;
                float endY = move ? coord(target.y * height + step.endDy, height) : y;
                if (step.type == MacroStep.Type.MOVE_REL) {
                    x = coord(target.x * width, width);
                    y = coord(target.y * height, height);
                    endX = coord(x + step.dx, width);
                    endY = coord(y + step.dy, height);
                }
                result.touches.add(new Touch(time, time + duration, x, y, endX, endY));
                time += duration;
            }
        }
        for (Touch touch : held.values()) time = Math.max(time, touch.start + 1L);
        for (Touch touch : held.values()) touch.end = time;
        result.duration = Math.max(1L, time);
        if (result.duration > 60000L) throw new IllegalArgumentException("แต่ละรอบมาโครต้องไม่เกิน 60 วินาที");
        return result;
    }

    private static float coord(float value, int size) {
        return Math.max(1f, Math.min(Math.max(1f, size - 2f), value));
    }
}
