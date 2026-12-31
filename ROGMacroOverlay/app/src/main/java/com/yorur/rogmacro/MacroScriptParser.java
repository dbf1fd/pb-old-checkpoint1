package com.yorur.rogmacro;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bidirectional Logitech/ROG-style Macro Script parser & formatter.
 * Supports:
 *   - Simple point script: Down(1), Up(1), Tap(1, 30), Sleep(15)
 *   - Logitech G HUB Lua: PressMouseButton(1), ReleaseMouseButton(1),
 *                         PressKey("3"), ReleaseKey("3"), PressAndReleaseKey("3"), Sleep(15)
 * Automatically maps point numbers (1, 2, 3...) and Logitech keys to TriggerProfile.targets.
 */
public final class MacroScriptParser {
    private MacroScriptParser() {}

    public static final class ParseResult {
        public final boolean ok;
        public final int stepCount;
        public final String summary;
        public ParseResult(boolean ok, int stepCount, String summary) {
            this.ok = ok;
            this.stepCount = stepCount;
            this.summary = summary;
        }
    }

    public static String toScript(TriggerProfile p) {
        if (p == null) return "";
        p.ensureTargetsValid();
        StringBuilder sb = new StringBuilder();
        for (MacroStep s : p.steps) {
            if (s == null) continue;
            int pt = p.targetIndexOf(s.targetId) + 1;
            switch (s.type) {
                case DOWN:
                    sb.append("Down(").append(pt).append(")\n");
                    break;
                case UP:
                    sb.append("Up(").append(pt).append(")\n");
                    break;
                case TAP:
                    sb.append("Tap(").append(pt).append(", ").append(Math.max(1L, s.durationMs)).append(")\n");
                    break;
                case SLEEP:
                    sb.append("Sleep(").append(Math.max(1L, s.durationMs)).append(")\n");
                    break;
                default:
                    break;
            }
        }
        return sb.toString().trim();
    }

    private static TargetPoint ensurePointAt(TriggerProfile p, int oneBasedIdx, String labelHint) {
        p.ensureTargetsValid();
        while (p.targets.size() < oneBasedIdx) {
            TargetPoint tp = p.addNewTarget();
            if (p.targets.size() == oneBasedIdx && labelHint != null && !labelHint.isEmpty()) {
                tp.label = labelHint;
            }
        }
        return p.targets.get(Math.max(0, oneBasedIdx - 1));
    }

    private static final Pattern P_DOWN = Pattern.compile("(?i)^(?:down|press)\\s*\\(\\s*(\\d+)\\s*\\)$");
    private static final Pattern P_UP = Pattern.compile("(?i)^(?:up|release)\\s*\\(\\s*(\\d+)\\s*\\)$");
    private static final Pattern P_TAP = Pattern.compile("(?i)^tap\\s*\\(\\s*(\\d+)(?:\\s*,\\s*(\\d+))?\\s*\\)$");
    private static final Pattern P_SLEEP = Pattern.compile("(?i)^(?:sleep|wait|delay)\\s*\\(\\s*(\\d+)\\s*\\)$");

    // Logitech G HUB Lua patterns
    private static final Pattern P_L_PMB = Pattern.compile("(?i)^PressMouseButton\\s*\\(\\s*(\\d+)\\s*\\)$");
    private static final Pattern P_L_RMB = Pattern.compile("(?i)^ReleaseMouseButton\\s*\\(\\s*(\\d+)\\s*\\)$");
    private static final Pattern P_L_PK = Pattern.compile("(?i)^PressKey\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)$");
    private static final Pattern P_L_RK = Pattern.compile("(?i)^ReleaseKey\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)$");
    private static final Pattern P_L_PAR = Pattern.compile("(?i)^PressAndReleaseKey\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)$");

    public static ParseResult applyScript(TriggerProfile p, String raw) {
        if (p == null) return new ParseResult(false, 0, "ไม่พบโปรไฟล์");
        if (raw == null || raw.trim().isEmpty()) return new ParseResult(false, 0, "สคริปต์ว่าง");

        p.ensureTargetsValid();
        List<MacroStep> out = new ArrayList<>();
        // Map Logitech key names ("mouse:1" -> 1, "key:3" -> 2, "key:1" -> 3...)
        Map<String, Integer> keyToPoint = new LinkedHashMap<>();
        keyToPoint.put("mouse:1", 1);

        String[] lines = raw.split("\\r?\\n");
        for (String orig : lines) {
            // Strip Lua/JS comments
            String line = orig.replaceAll("--.*$", "").replaceAll("//.*$", "").trim();
            if (line.endsWith(";")) line = line.substring(0, line.length() - 1).trim();
            if (line.isEmpty()) continue;

            Matcher m;
            if ((m = P_SLEEP.matcher(line)).matches()) {
                long ms = Math.max(1L, Math.min(10000L, Long.parseLong(m.group(1))));
                out.add(MacroStep.sleep(ms));
            } else if ((m = P_DOWN.matcher(line)).matches()) {
                int idx = Math.max(1, Math.min(12, Integer.parseInt(m.group(1))));
                TargetPoint tp = ensurePointAt(p, idx, "จุด " + idx);
                out.add(MacroStep.down(tp.id));
            } else if ((m = P_UP.matcher(line)).matches()) {
                int idx = Math.max(1, Math.min(12, Integer.parseInt(m.group(1))));
                TargetPoint tp = ensurePointAt(p, idx, "จุด " + idx);
                out.add(MacroStep.up(tp.id));
            } else if ((m = P_TAP.matcher(line)).matches()) {
                int idx = Math.max(1, Math.min(12, Integer.parseInt(m.group(1))));
                long ms = m.group(2) != null ? Math.max(1L, Math.min(10000L, Long.parseLong(m.group(2)))) : 25L;
                TargetPoint tp = ensurePointAt(p, idx, "จุด " + idx);
                out.add(MacroStep.tap(tp.id, ms));
            } else if ((m = P_L_PMB.matcher(line)).matches()) {
                String k = "mouse:" + m.group(1);
                int idx = keyToPoint.computeIfAbsent(k, x -> keyToPoint.size() + 1);
                TargetPoint tp = ensurePointAt(p, idx, idx == 1 ? "ยิง" : ("M" + m.group(1)));
                out.add(MacroStep.down(tp.id));
            } else if ((m = P_L_RMB.matcher(line)).matches()) {
                String k = "mouse:" + m.group(1);
                int idx = keyToPoint.computeIfAbsent(k, x -> keyToPoint.size() + 1);
                TargetPoint tp = ensurePointAt(p, idx, idx == 1 ? "ยิง" : ("M" + m.group(1)));
                out.add(MacroStep.up(tp.id));
            } else if ((m = P_L_PK.matcher(line)).matches()) {
                String keyName = m.group(1);
                String k = "key:" + keyName.toLowerCase();
                int idx = keyToPoint.computeIfAbsent(k, x -> keyToPoint.size() + 1);
                TargetPoint tp = ensurePointAt(p, idx, keyName);
                out.add(MacroStep.down(tp.id));
            } else if ((m = P_L_RK.matcher(line)).matches()) {
                String keyName = m.group(1);
                String k = "key:" + keyName.toLowerCase();
                int idx = keyToPoint.computeIfAbsent(k, x -> keyToPoint.size() + 1);
                TargetPoint tp = ensurePointAt(p, idx, keyName);
                out.add(MacroStep.up(tp.id));
            } else if ((m = P_L_PAR.matcher(line)).matches()) {
                String keyName = m.group(1);
                String k = "key:" + keyName.toLowerCase();
                int idx = keyToPoint.computeIfAbsent(k, x -> keyToPoint.size() + 1);
                TargetPoint tp = ensurePointAt(p, idx, keyName);
                out.add(MacroStep.tap(tp.id, 25L));
            }
        }

        if (out.isEmpty()) {
            return new ParseResult(false, 0, "ไม่พบคำสั่งมาโคร (ใช้ Down(1), Up(1), Tap(1,30), Sleep(15) หรือโค้ด Logitech Lua)");
        }
        p.steps.clear();
        p.steps.addAll(out);
        return new ParseResult(true, out.size(), "แปลงสำเร็จ " + out.size() + " สเต็ป (" + p.targets.size() + " จุด)");
    }
}
