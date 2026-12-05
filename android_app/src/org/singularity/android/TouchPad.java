package org.singularity.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import org.json.JSONObject;

/**
 * Native PC-FPS touch overlay designed for Singularity (2010):
 * - Smooth VSync-paced (60/90/120 Hz) movement stick with auto-resume Sprint (LShift)
 * - Glitch-free 1:1 DirectInput mouse look (zero WM_MOUSEMOVE camera jumps on aim/tap)
 * - Ergonomic combat layout: Sprint moved off the left stick side onto the right combat cluster;
 *   TMD / МВП cluster: Возраст (Q), Импульс (M3), Гравит. (E); no "WASD" clutter above stick
 * - Neutral Singularity HUD theme by default + switchable Classic colorful theme
 * - Long-press MENU (Esc) opens a translucent Singularity controls menu & full drag/resize layout editor
 *   whose layout and theme persist across launches in SharedPreferences.
 */
final class TouchPad extends View {
    static final int THEME_SINGULARITY = 0;
    static final int THEME_CLASSIC = 1;

    static final String PREF_LAYOUT = "hudLayoutV1";
    static final String PREF_THEME = "hudTheme";

    interface Actions {
        void onKey(int vk, int scan, boolean extended, boolean down);
        void onMouseDelta(int dx, int dy, int dz);
        void onMouseButton(int button, boolean down, int x, int y);
        void onMouseMove(int x, int y);
        void onOpenControlsMenu();
        void onEditSelectionChanged(String label, float scale);
    }

    // Special action codes
    private static final int ACT_LMB = -1;
    private static final int ACT_RMB = -2;
    private static final int ACT_MMB = -3;
    private static final int ACT_WEAPON = -4;
    private static final int ACT_CURSOR_MODE = -5;
    private static final int ACT_HIDE_HUD = -6;

    // Style kinds
    private static final int ST_NORMAL = 0;
    private static final int ST_FIRE = 1;
    private static final int ST_TMD = 2;
    private static final int ST_HEAL = 3;
    private static final int ST_TOP = 4;

    private static final long MENU_LONG_PRESS_MS = 480L;
    private static final long SPRINT_REPRESS_GAP_MS = 45L;

    private static final class Btn {
        final String id;
        final float xNorm, yNorm, wDp, hDp;
        final boolean fromRight, fromBottom, centred, round, allowDragAim;
        final int vk, scan, style;
        final String label, sub;
        boolean down;
        float customCxNorm = -1f;
        float customCyNorm = -1f;
        float scale = 1.0f;
        final RectF rect = new RectF();

        Btn(String id, float x, float y, float w, float h, boolean fromRight, boolean fromBottom,
            boolean centred, boolean round, boolean allowDragAim, int vk, int scan, int style,
            String label, String sub) {
            this.id = id;
            this.xNorm = x; this.yNorm = y; this.wDp = w; this.hDp = h;
            this.fromRight = fromRight; this.fromBottom = fromBottom; this.centred = centred;
            this.round = round; this.allowDragAim = allowDragAim;
            this.vk = vk; this.scan = scan; this.style = style;
            this.label = label; this.sub = sub;
        }
    }

    private final Actions actions;
    private float density;
    private float sc = 1f;

    // Look sensitivity (DirectInput counts per dp of finger drag — symmetric X & Y)
    private float lookSens = 2.1f;
    private float remX = 0f, remY = 0f;

    // Modes & toggles
    private boolean cursorMode = false;
    private boolean hudHidden = false;
    private boolean editMode = false;
    private int hudTheme = THEME_SINGULARITY;
    private boolean weaponSlot2 = false;

    // Sprint state machine (guarantees clean UP -> gap -> DOWN for UE3 CB_DASH auto-resume)
    private boolean sprintBtnDown = false;
    private boolean autoSprintDown = false;
    private boolean sprintSent = false;
    private long lastSprintUpMs = 0L;
    private final Runnable sprintDownTask;

    // Long-press on MENU (Esc) button opens translucent Singularity controls popup
    private int menuPtr = -1;
    private float menuDownX, menuDownY;
    private boolean menuLongFired = false;
    private final Runnable menuLongPressTask;

    // Game resolution for Cursor mode coordinate mapping
    private int gameW = 992, gameH = 472;

    // Built-in FPS HUD state (always drawn crisply on top)
    private boolean showFps = true;
    private String fpsText = "… FPS";
    private int fpsColor = 0xFFCCCCCC;

    // Left floating movement stick
    private int movePtr = -1;
    private float stickCxNorm = -1f, stickCyNorm = -1f, stickScale = 1.0f;
    private float moveRestX, moveRestY, moveRadius, moveBaseX, moveBaseY, moveKnobX, moveKnobY;
    private boolean keyW, keyS, keyA, keyD;

    // Right free-look pointer (supports seamless hand-off between Fire/Aim drag and free finger)
    private int lookPtr = -1;
    private float lookLastX, lookLastY;
    private boolean lookFromBtn;

    // Cursor-mode tap pointer
    private int cursorPtr = -1;
    private float cursorDownX, cursorDownY;
    private boolean cursorDragged;

    // Layout editor state
    private Btn editSelectedBtn = null;
    private boolean editSelectedStick = false;
    private int editDragPtr = -1;
    private float editGrabOffX, editGrabOffY;

    // Active button owners by pointer ID
    private final SparseArray<Btn> owners = new SparseArray<>();

    // Coordinates are in a 400-unit virtual height space (scaled smoothly for any phone/tablet)
    private final Btn[] btns = {
        // ---- Top utility bar (always visible) ----
        new Btn("menu",    -130, 10, 56, 26, false, false, true,  false, false, 0x1B, 0x01, ST_TOP,    L10n.t("МЕНЮ", "MENU"), "Esc"),
        new Btn("select",   -66, 10, 56, 26, false, false, true,  false, false, 0x0D, 0x1C, ST_TOP,    L10n.t("ВЫБОР", "SELECT"), "Enter"),
        new Btn("cursor",    -2, 10, 68, 26, false, false, true,  false, false, ACT_CURSOR_MODE, 0, ST_TOP, L10n.t("КУРСОР", "CURSOR"), null),
        new Btn("hide",      74, 10, 56, 26, false, false, true,  false, false, ACT_HIDE_HUD,    0, ST_TOP, L10n.t("СКРЫТЬ", "HIDE"), null),

        // ---- Left side: utilities + secondary claw Fire (Sprint moved to right side!) ----
        new Btn("medkit",    20, 44, 58, 32, false, false, false, false, false, 0x48, 0x23, ST_HEAL,   L10n.t("АПТЕЧКА", "MEDKIT"), "H"),
        new Btn("scan",      86, 44, 54, 32, false, false, false, false, false, 0x46, 0x21, ST_TMD,    L10n.t("СКАН", "SCAN"), "F"),
        new Btn("fire_l",    24, 94, 54, 54, false, false, false, true,  false, ACT_LMB, 0, ST_FIRE,   L10n.t("ОГОНЬ", "FIRE"), null),

        // ---- Right side: TMD / МВП time powers (top-right bar) ----
        new Btn("age",      148, 44, 56, 38, true,  false, false, false, false, 0x51, 0x10, ST_TMD,    L10n.t("ВОЗРАСТ", "AGE"), "Q"),
        new Btn("impulse",   84, 44, 56, 38, true,  false, false, false, false, ACT_MMB, 0, ST_TMD,    L10n.t("ИМПУЛЬС", "IMPULSE"), "M3"),
        new Btn("grav",      20, 44, 56, 38, true,  false, false, false, false, 0x45, 0x12, ST_TMD,    L10n.t("ГРАВИТ.", "GRAV."), "E"),

        // ---- Right side: ergonomic combat arc (with Sprint on right side!) ----
        new Btn("sprint",   166, 178, 54, 38, true, true,  false, false, false, 0xA0, 0x2A, ST_NORMAL, L10n.t("БЕГ", "RUN"), "Shift"),
        new Btn("jump",      18, 150, 52, 52, true, true,  false, true,  false, 0x20, 0x39, ST_NORMAL, L10n.t("ПРЫЖОК", "JUMP"), null),
        new Btn("aim",      166, 110, 54, 54, true, true,  false, true,  true,  ACT_RMB, 0, ST_NORMAL, L10n.t("ПРИЦЕЛ", "AIM"), null),
        new Btn("fire_r",    84,  90, 70, 70, true, true,  false, true,  true,  ACT_LMB, 0, ST_FIRE,   L10n.t("ОГОНЬ", "FIRE"), null),
        new Btn("crouch",    18,  86, 50, 50, true, true,  false, true,  false, 0x43, 0x2E, ST_NORMAL, L10n.t("ПРИСЕД", "CROUCH"), "C"),
        new Btn("use",      164,  40, 54, 40, true, true,  false, false, false, 0x52, 0x13, ST_NORMAL, L10n.t("ИСП/R", "USE/R"), "R"),
        new Btn("weapon",    86,  28, 62, 36, true, true,  false, false, false, ACT_WEAPON, 0, ST_NORMAL, L10n.t("ОРУЖИЕ", "WEAPON"), "1/2"),
    };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fpsBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fpsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmpRect = new RectF();

    TouchPad(Context context, Actions actions) {
        super(context);
        this.actions = actions;
        this.sprintDownTask = () -> {
            if ((sprintBtnDown || autoSprintDown) && !sprintSent) {
                sprintSent = true;
                this.actions.onKey(0xA0, 0x2A, false, true);
            }
        };
        this.menuLongPressTask = () -> {
            if (menuPtr >= 0 && !editMode) {
                menuLongFired = true;
                menuPtr = -1;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                releaseAll();
                this.actions.onOpenControlsMenu();
            }
        };
        density = context.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE);
        editPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(0x22D6DEE8);
        gridPaint.setStrokeWidth(1f);
        text.setColor(0xFFEAEFF5);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        subText.setColor(0xB8C8D2DC);
        subText.setTextAlign(Paint.Align.CENTER);
        subText.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        fpsBg.setColor(0xA80B0D12);
        fpsPaint.setTypeface(Typeface.MONOSPACE);
        fpsPaint.setFakeBoldText(true);
        fpsPaint.setTextAlign(Paint.Align.LEFT);
        setClickable(true);
    }

    void setSensitivity(float mult) {
        lookSens = 2.1f * Math.max(0.3f, Math.min(4.0f, mult));
    }

    int getHudTheme() {
        return hudTheme;
    }

    void setHudTheme(int theme) {
        hudTheme = (theme == THEME_CLASSIC) ? THEME_CLASSIC : THEME_SINGULARITY;
        invalidate();
    }

    boolean isEditMode() {
        return editMode;
    }

    void setEditMode(boolean on) {
        if (editMode == on) return;
        releaseAll();
        editMode = on;
        editDragPtr = -1;
        if (on) {
            editSelectedBtn = btns[13]; // default select main Fire button
            editSelectedStick = false;
            notifyEditSelection();
        } else {
            editSelectedBtn = null;
            editSelectedStick = false;
        }
        invalidate();
    }

    private void notifyEditSelection() {
        if (!editMode) return;
        if (editSelectedStick) {
            actions.onEditSelectionChanged(L10n.t("Стик движения", "Movement Stick"), stickScale);
        } else if (editSelectedBtn != null) {
            actions.onEditSelectionChanged(editSelectedBtn.label, editSelectedBtn.scale);
        } else {
            actions.onEditSelectionChanged(L10n.t("Нажмите элемент", "Tap any element"), 1.0f);
        }
    }

    void adjustSelectedScale(float delta) {
        if (!editMode) return;
        if (editSelectedStick) {
            stickScale = clamp(Math.round((stickScale + delta) * 20f) / 20f, 0.70f, 1.45f);
            applyLayout(getWidth(), getHeight());
            notifyEditSelection();
            invalidate();
        } else if (editSelectedBtn != null) {
            editSelectedBtn.scale = clamp(Math.round((editSelectedBtn.scale + delta) * 20f) / 20f, 0.65f, 1.50f);
            applyLayout(getWidth(), getHeight());
            notifyEditSelection();
            invalidate();
        }
    }

    void loadPrefs(SharedPreferences prefs) {
        hudTheme = prefs.getInt(PREF_THEME, THEME_SINGULARITY) == THEME_CLASSIC ? THEME_CLASSIC : THEME_SINGULARITY;
        clearCustomPositions();
        String raw = prefs.getString(PREF_LAYOUT, null);
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONObject root = new JSONObject(raw);
                JSONObject stickObj = root.optJSONObject("stick");
                if (stickObj != null) {
                    stickCxNorm = (float) stickObj.optDouble("x", -1.0);
                    stickCyNorm = (float) stickObj.optDouble("y", -1.0);
                    stickScale = clamp((float) stickObj.optDouble("s", 1.0), 0.70f, 1.45f);
                }
                for (Btn b : btns) {
                    JSONObject o = root.optJSONObject(b.id);
                    if (o != null) {
                        b.customCxNorm = (float) o.optDouble("x", -1.0);
                        b.customCyNorm = (float) o.optDouble("y", -1.0);
                        b.scale = clamp((float) o.optDouble("s", 1.0), 0.65f, 1.50f);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (getWidth() > 0 && getHeight() > 0) applyLayout(getWidth(), getHeight());
        invalidate();
    }

    void saveLayout(SharedPreferences prefs) {
        try {
            JSONObject root = new JSONObject();
            if (stickCxNorm >= 0f || Math.abs(stickScale - 1.0f) > 0.005f) {
                JSONObject s = new JSONObject();
                s.put("x", stickCxNorm);
                s.put("y", stickCyNorm);
                s.put("s", stickScale);
                root.put("stick", s);
            }
            for (Btn b : btns) {
                if (b.customCxNorm >= 0f || Math.abs(b.scale - 1.0f) > 0.005f) {
                    JSONObject o = new JSONObject();
                    o.put("x", b.customCxNorm);
                    o.put("y", b.customCyNorm);
                    o.put("s", b.scale);
                    root.put(b.id, o);
                }
            }
            prefs.edit().putString(PREF_LAYOUT, root.toString()).apply();
        } catch (Throwable ignored) {}
    }

    void resetLayout(SharedPreferences prefs, boolean persist) {
        clearCustomPositions();
        if (persist && prefs != null) {
            prefs.edit().remove(PREF_LAYOUT).apply();
        }
        if (getWidth() > 0 && getHeight() > 0) applyLayout(getWidth(), getHeight());
        notifyEditSelection();
        invalidate();
    }

    private void clearCustomPositions() {
        stickCxNorm = -1f;
        stickCyNorm = -1f;
        stickScale = 1.0f;
        for (Btn b : btns) {
            b.customCxNorm = -1f;
            b.customCyNorm = -1f;
            b.scale = 1.0f;
        }
    }

    void setFpsOverlay(boolean show, float fps, float ms, float gpuMs, int gw, int gh, String driver) {
        boolean prevShow = this.showFps;
        String prevText = this.fpsText;
        this.showFps = show;
        if (gw > 0 && gh > 0) { this.gameW = gw; this.gameH = gh; }
        if (fps > 0.1f) {
            this.fpsText = String.format(java.util.Locale.US, "%.0f FPS · %.1fms (Pres %.1fms) · %dx%d · %s",
                fps, ms, gpuMs, gw, gh, driver);
            this.fpsColor = fps >= 45f ? 0xFF66FF88 : (fps >= 25f ? 0xFFFFDD55 : 0xFFFF6666);
        } else {
            this.fpsText = "… FPS · " + driver;
            this.fpsColor = 0xFFCCCCCC;
        }
        if (prevShow != show || (show && !this.fpsText.equals(prevText))) invalidate();
    }

    private void applyLayout(int w, int h) {
        if (w <= 0 || h <= 0) return;
        sc = h / 400f * 0.90f;
        float safeLeft = Math.max(18f * sc, w * 0.045f); // clear punch-hole / curved corners
        float safeRight = Math.max(14f * sc, w * 0.025f);
        for (Btn b : btns) {
            float bw = b.wDp * sc * b.scale;
            float bh = b.hDp * sc * b.scale;
            float x, y;
            if (b.customCxNorm >= 0f && b.customCyNorm >= 0f) {
                float cx = clamp(b.customCxNorm * w, bw * 0.5f + 4f, w - bw * 0.5f - 4f);
                float cy = clamp(b.customCyNorm * h, bh * 0.5f + 4f, h - bh * 0.5f - 4f);
                x = cx - bw * 0.5f;
                y = cy - bh * 0.5f;
            } else {
                float defW = b.wDp * sc, defH = b.hDp * sc;
                float defX;
                if (b.centred) defX = w / 2f + b.xNorm * sc;
                else if (b.fromRight) defX = w - safeRight - (b.xNorm + b.wDp) * sc;
                else defX = safeLeft + b.xNorm * sc;
                float defY = b.fromBottom ? h - (b.yNorm + b.hDp) * sc : b.yNorm * sc;
                float cx = defX + defW * 0.5f;
                float cy = defY + defH * 0.5f;
                x = clamp(cx - bw * 0.5f, 4f, w - bw - 4f);
                y = clamp(cy - bh * 0.5f, 4f, h - bh - 4f);
            }
            b.rect.set(x, y, x + bw, y + bh);
        }
        moveRadius = 54f * sc * stickScale;
        if (stickCxNorm >= 0f && stickCyNorm >= 0f) {
            moveRestX = clamp(stickCxNorm * w, moveRadius + 6f, w - moveRadius - 6f);
            moveRestY = clamp(stickCyNorm * h, moveRadius + 6f, h - moveRadius - 6f);
        } else {
            moveRestX = safeLeft + 92f * sc;
            moveRestY = h - 106f * sc;
        }
        if (movePtr < 0) {
            moveBaseX = moveKnobX = moveRestX;
            moveBaseY = moveKnobY = moveRestY;
        }
        stroke.setStrokeWidth(Math.max(2f, 1.35f * sc));
        editPaint.setStrokeWidth(Math.max(2.5f, 1.8f * sc));
        fpsPaint.setTextSize(Math.max(22f, 10.8f * sc));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        applyLayout(w, h);
        resetMoveStick();
        if (android.os.Build.VERSION.SDK_INT >= 29 && w > 0 && h > 0) {
            java.util.List<Rect> excl = new java.util.ArrayList<>();
            excl.add(new Rect(0, 0, w, h));
            setSystemGestureExclusionRects(excl);
        }
    }

    private void resetMoveStick() {
        movePtr = -1;
        moveBaseX = moveKnobX = moveRestX;
        moveBaseY = moveKnobY = moveRestY;
        setMoveKeys(false, false, false, false, false);
    }

    void releaseAll() {
        removeCallbacks(menuLongPressTask);
        removeCallbacks(sprintDownTask);
        menuPtr = -1;
        menuLongFired = false;
        owners.clear();
        for (Btn b : btns) {
            if (b.down) triggerBtn(b, false);
        }
        resetMoveStick();
        if (sprintSent) {
            sprintSent = false;
            lastSprintUpMs = SystemClock.uptimeMillis();
            actions.onKey(0xA0, 0x2A, false, false);
        }
        sprintBtnDown = false;
        autoSprintDown = false;
        lookPtr = -1;
        lookFromBtn = false;
        cursorPtr = -1;
        remX = remY = 0f;
        invalidate();
    }

    private void setMoveKeys(boolean w, boolean s, boolean a, boolean d, boolean autoSprint) {
        if (w != keyW) { keyW = w; actions.onKey(0x57, 0x11, false, w); actions.onKey(0x26, 0x48, true, w); }
        if (s != keyS) { keyS = s; actions.onKey(0x53, 0x1F, false, s); actions.onKey(0x28, 0x50, true, s); }
        if (a != keyA) { keyA = a; actions.onKey(0x41, 0x1E, false, a); actions.onKey(0x25, 0x4B, true, a); }
        if (d != keyD) { keyD = d; actions.onKey(0x44, 0x20, false, d); actions.onKey(0x27, 0x4D, true, d); }
        if (autoSprint != autoSprintDown) {
            autoSprintDown = autoSprint;
            updateSprint();
        }
    }

    /**
     * Ensures UE3's PressChainButton CB_DASH / ReleaseChainButton CB_DASH always sees a distinct
     * frame gap (>= 45 ms) between LShift UP and a subsequent LShift DOWN so re-pushing the stick
     * forward reliably resumes sprinting every single time without lifting the thumb.
     */
    private void updateSprint() {
        boolean want = sprintBtnDown || autoSprintDown;
        removeCallbacks(sprintDownTask);
        if (!want) {
            if (sprintSent) {
                sprintSent = false;
                lastSprintUpMs = SystemClock.uptimeMillis();
                actions.onKey(0xA0, 0x2A, false, false);
            }
            return;
        }
        if (!sprintSent) {
            long elapsed = SystemClock.uptimeMillis() - lastSprintUpMs;
            if (elapsed >= SPRINT_REPRESS_GAP_MS) {
                sprintSent = true;
                actions.onKey(0xA0, 0x2A, false, true);
            } else {
                postDelayed(sprintDownTask, SPRINT_REPRESS_GAP_MS - elapsed);
            }
        }
    }

    /**
     * Re-pulses LShift if the player is still holding the stick in the auto-sprint zone after
     * releasing Aim, Fire, Crouch or Jump (actions that cancel sprint in Singularity).
     */
    private void repulseSprintIfActive() {
        if (!(sprintBtnDown || autoSprintDown)) return;
        removeCallbacks(sprintDownTask);
        if (sprintSent) {
            sprintSent = false;
            lastSprintUpMs = SystemClock.uptimeMillis();
            actions.onKey(0xA0, 0x2A, false, false);
        }
        postDelayed(sprintDownTask, SPRINT_REPRESS_GAP_MS);
    }

    private void updateMoveStick(float x, float y) {
        float rawDx = x - moveBaseX, rawDy = y - moveBaseY;
        float dist = (float) Math.hypot(rawDx, rawDy);
        float dx = rawDx, dy = rawDy;
        if (dist > moveRadius) {
            dx *= moveRadius / dist;
            dy *= moveRadius / dist;
        }
        moveKnobX = moveBaseX + dx;
        moveKnobY = moveBaseY + dy;
        float nx = dx / moveRadius, ny = dy / moveRadius;
        boolean w = ny < -0.22f;
        boolean s = ny >  0.28f;
        boolean a = nx < -0.28f;
        boolean d = nx >  0.28f;
        boolean autoSprint;
        if (autoSprintDown) {
            // Stay in sprint until the thumb clearly drops back into walk zone (clean hysteresis)
            autoSprint = (ny < -0.66f && Math.abs(nx) < 0.76f);
        } else {
            // Trigger sprint cleanly when pushed to the top rim (including slight diagonal forward)
            autoSprint = (ny < -0.78f && Math.abs(nx) < 0.65f)
                || (rawDy < -moveRadius * 0.85f && Math.abs(rawDx) < moveRadius * 0.72f);
        }
        setMoveKeys(w, s, a, d, autoSprint);
    }

    private void sendLookDelta(float dxPx, float dyPx) {
        // Guard against any impossible single-event jump (e.g. OS pointer glitch)
        float maxStep = 180f * Math.max(1f, density);
        if (Math.abs(dxPx) > maxStep || Math.abs(dyPx) > maxStep) return;
        float scale = lookSens / Math.max(1f, density);
        remX += dxPx * scale;
        remY += dyPx * scale;
        int ix = (int) remX;
        int iy = (int) remY;
        if (ix != 0 || iy != 0) {
            remX -= ix;
            remY -= iy;
            actions.onMouseDelta(ix, iy, 0);
        }
    }

    private void triggerBtn(Btn b, boolean down) {
        b.down = down;
        if (b.vk == ACT_LMB) {
            actions.onMouseButton(0, down, -1, -1);
            if (!down) repulseSprintIfActive();
        } else if (b.vk == ACT_RMB) {
            actions.onMouseButton(1, down, -1, -1);
            if (!down) repulseSprintIfActive();
        } else if (b.vk == ACT_MMB) {
            actions.onMouseButton(2, down, -1, -1);
        } else if (b.vk == ACT_WEAPON) {
            if (down) {
                weaponSlot2 = !weaponSlot2;
                int vk = weaponSlot2 ? 0x32 : 0x31;    // '2' or '1'
                int scan = weaponSlot2 ? 0x03 : 0x02;
                actions.onKey(vk, scan, false, true);
                actions.onMouseDelta(0, 0, 1);         // also wheel-up (bound to weapon switch)
                postDelayed(() -> actions.onKey(vk, scan, false, false), 60);
            }
        } else if (b.vk == ACT_CURSOR_MODE) {
            if (down) cursorMode = !cursorMode;
        } else if (b.vk == ACT_HIDE_HUD) {
            if (down) hudHidden = !hudHidden;
        } else if (b.vk == 0xA0) {
            sprintBtnDown = down;
            updateSprint();
        } else {
            actions.onKey(b.vk, b.scan, false, down);
            if (!down && (b.vk == 0x43 || b.vk == 0x20)) repulseSprintIfActive();
        }
    }

    private Btn hitBtn(float x, float y, boolean includeHidden) {
        float slop = (includeHidden ? 6f : 5f) * density;
        // Iterate in reverse so topmost drawn buttons win if overlapping in edit mode
        for (int i = btns.length - 1; i >= 0; i--) {
            Btn b = btns[i];
            if (!includeHidden && hudHidden && b.style != ST_TOP) continue;
            if (x >= b.rect.left - slop && x <= b.rect.right + slop
                && y >= b.rect.top - slop && y <= b.rect.bottom + slop) {
                return b;
            }
        }
        return null;
    }

    private boolean hitStick(float x, float y) {
        return Math.hypot(x - moveRestX, y - moveRestY) <= moveRadius + 10f * density;
    }

    private int toGameX(float vx) {
        int vw = Math.max(1, getWidth());
        return Math.max(0, Math.min(gameW - 1, (int) (vx * gameW / vw)));
    }

    private int toGameY(float vy) {
        int vh = Math.max(1, getHeight());
        return Math.max(0, Math.min(gameH - 1, (int) (vy * gameH / vh)));
    }

    private boolean handleEditTouch(MotionEvent e) {
        int action = e.getActionMasked();
        int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                float x = e.getX(), y = e.getY();
                editDragPtr = e.getPointerId(0);
                Btn b = hitBtn(x, y, true);
                if (b != null) {
                    editSelectedBtn = b;
                    editSelectedStick = false;
                    editGrabOffX = b.rect.centerX() - x;
                    editGrabOffY = b.rect.centerY() - y;
                    notifyEditSelection();
                } else if (hitStick(x, y)) {
                    editSelectedBtn = null;
                    editSelectedStick = true;
                    editGrabOffX = moveRestX - x;
                    editGrabOffY = moveRestY - y;
                    notifyEditSelection();
                } else {
                    editDragPtr = -1;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (editDragPtr < 0) return true;
                int idx = e.findPointerIndex(editDragPtr);
                if (idx < 0) return true;
                float cx = e.getX(idx) + editGrabOffX;
                float cy = e.getY(idx) + editGrabOffY;
                if (editSelectedStick) {
                    moveRestX = clamp(cx, moveRadius + 6f, w - moveRadius - 6f);
                    moveRestY = clamp(cy, moveRadius + 6f, h - moveRadius - 6f);
                    moveBaseX = moveKnobX = moveRestX;
                    moveBaseY = moveKnobY = moveRestY;
                    stickCxNorm = moveRestX / w;
                    stickCyNorm = moveRestY / h;
                    postInvalidateOnAnimation();
                } else if (editSelectedBtn != null) {
                    float hw = editSelectedBtn.rect.width() * 0.5f;
                    float hh = editSelectedBtn.rect.height() * 0.5f;
                    float ncx = clamp(cx, hw + 4f, w - hw - 4f);
                    float ncy = clamp(cy, hh + 4f, h - hh - 4f);
                    editSelectedBtn.rect.set(ncx - hw, ncy - hh, ncx + hw, ncy + hh);
                    editSelectedBtn.customCxNorm = ncx / w;
                    editSelectedBtn.customCyNorm = ncy / h;
                    postInvalidateOnAnimation();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (action == MotionEvent.ACTION_CANCEL || e.getPointerId(e.getActionIndex()) == editDragPtr) {
                    editDragPtr = -1;
                }
                return true;
            }
        }
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (editMode) return handleEditTouch(e);

        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = e.getActionIndex();
                int id = e.getPointerId(idx);
                float x = e.getX(idx), y = e.getY(idx);
                boolean dirty = false;
                Btn b = hitBtn(x, y, false);
                if (b != null) {
                    owners.put(id, b);
                    if (b.vk == 0x1B) {
                        // MENU (Esc): hold 480ms opens Singularity controls popup, quick tap sends Esc
                        b.down = true;
                        menuPtr = id;
                        menuDownX = x;
                        menuDownY = y;
                        menuLongFired = false;
                        removeCallbacks(menuLongPressTask);
                        postDelayed(menuLongPressTask, MENU_LONG_PRESS_MS);
                    } else {
                        triggerBtn(b, true);
                    }
                    dirty = true;
                    if (b.allowDragAim && lookPtr < 0 && !cursorMode) {
                        lookPtr = id;
                        lookLastX = x;
                        lookLastY = y;
                        lookFromBtn = true;
                    }
                } else if (cursorMode) {
                    if (cursorPtr < 0) {
                        cursorPtr = id;
                        cursorDownX = x;
                        cursorDownY = y;
                        cursorDragged = false;
                        actions.onMouseMove(toGameX(x), toGameY(y));
                    }
                } else if (!hudHidden && movePtr < 0 && isMoveZone(x, y)) {
                    movePtr = id;
                    // Keep enough headroom above touch point so pushing straight up always hits auto-sprint
                    float minBaseY = Math.max(moveRadius * 1.25f, 56f * sc);
                    float maxBaseY = getHeight() - moveRadius - 18f * sc;
                    moveBaseX = clamp(x, moveRadius + 6f, getWidth() * 0.46f);
                    moveBaseY = clamp(y, minBaseY, Math.max(minBaseY, maxBaseY));
                    updateMoveStick(x, y);
                    dirty = true;
                } else if (lookPtr < 0 || lookFromBtn) {
                    // Free touch on empty screen cleanly owns camera look with ZERO initial delta jump
                    // (even when Aim or Fire is currently held by another finger!)
                    lookPtr = id;
                    lookLastX = x;
                    lookLastY = y;
                    lookFromBtn = false;
                }
                if (dirty) postInvalidateOnAnimation();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                boolean moveMovedNow = false;
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    float x = e.getX(i), y = e.getY(i);
                    if (id == menuPtr) {
                        if (Math.hypot(x - menuDownX, y - menuDownY) > 20f * density) {
                            removeCallbacks(menuLongPressTask);
                        }
                    }
                    if (id == movePtr) {
                        updateMoveStick(x, y);
                        moveMovedNow = true;
                    } else if (id == lookPtr) {
                        sendLookDelta(x - lookLastX, y - lookLastY);
                        lookLastX = x;
                        lookLastY = y;
                    } else if (id == cursorPtr) {
                        if (Math.hypot(x - cursorDownX, y - cursorDownY) > 8f * density) cursorDragged = true;
                        actions.onMouseMove(toGameX(x), toGameY(y));
                    }
                }
                // Full VSync smoothness (60/90/120 Hz) for the stick, zero redraws on pure camera drag
                if (moveMovedNow) postInvalidateOnAnimation();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int idx = e.getActionIndex();
                int id = e.getPointerId(idx);
                float x = e.getX(idx), y = e.getY(idx);
                boolean dirty = false;
                Btn b = owners.get(id);
                if (b != null) {
                    owners.remove(id);
                    if (b.vk == 0x1B) {
                        b.down = false;
                        removeCallbacks(menuLongPressTask);
                        if (id == menuPtr) {
                            menuPtr = -1;
                            if (!menuLongFired) {
                                actions.onKey(0x1B, 0x01, false, true);
                                postDelayed(() -> actions.onKey(0x1B, 0x01, false, false), 50);
                            }
                        }
                    } else {
                        triggerBtn(b, false);
                    }
                    dirty = true;
                }
                if (id == movePtr) {
                    resetMoveStick();
                    dirty = true;
                }
                if (id == lookPtr) {
                    lookPtr = -1;
                    lookFromBtn = false;
                    // If a finger is still holding Fire/Aim, hand drag-aim back cleanly at its current position
                    for (int k = 0; k < owners.size(); k++) {
                        int oid = owners.keyAt(k);
                        Btn ob = owners.valueAt(k);
                        if (ob != null && ob.allowDragAim && !cursorMode) {
                            int pIdx = e.findPointerIndex(oid);
                            if (pIdx >= 0) {
                                lookPtr = oid;
                                lookLastX = e.getX(pIdx);
                                lookLastY = e.getY(pIdx);
                                lookFromBtn = true;
                                break;
                            }
                        }
                    }
                }
                if (id == cursorPtr) {
                    cursorPtr = -1;
                    int gx = toGameX(x), gy = toGameY(y);
                    actions.onMouseMove(gx, gy);
                    if (!cursorDragged) {
                        actions.onMouseButton(0, true, gx, gy);
                        postDelayed(() -> actions.onMouseButton(0, false, gx, gy), 50);
                    }
                }
                if (dirty) postInvalidateOnAnimation();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                releaseAll();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private boolean isMoveZone(float x, float y) {
        // Left side of screen OR near custom-placed stick if the user moved it
        if (Math.hypot(x - moveRestX, y - moveRestY) <= moveRadius * 1.55f) return true;
        return x < getWidth() * 0.42f && y > 44f * sc;
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();

        // Subtle alignment grid in layout edit mode
        if (editMode) {
            c.drawColor(0x52080A0F);
            float step = 36f * sc;
            for (float gx = step; gx < w; gx += step) c.drawLine(gx, 0, gx, h, gridPaint);
            for (float gy = step; gy < h; gy += step) c.drawLine(0, gy, w, gy, gridPaint);
        }

        // 1. Always-visible FPS / frametime / GPU HUD pill (bottom-left corner)
        if (showFps && fpsText != null && !editMode) {
            float padX = 9f * sc, padY = 4f * sc;
            float tw = fpsPaint.measureText(fpsText);
            float th = fpsPaint.getTextSize();
            float fx = Math.max(18f * sc, w * 0.045f);
            float fy = h - th - padY * 2f - 6f * sc;
            tmpRect.set(fx, fy, fx + tw + padX * 2f, fy + th + padY * 2f);
            c.drawRoundRect(tmpRect, 6f * sc, 6f * sc, fpsBg);
            fpsPaint.setColor(fpsColor);
            c.drawText(fpsText, fx + padX, fy + padY + th * 0.84f, fpsPaint);
        }

        // 2. Left movement stick (always visible in edit mode; hidden only if HUD hidden or cursor mode)
        if (editMode || (!hudHidden && !cursorMode)) {
            boolean held = !editMode && movePtr >= 0;
            boolean classic = (hudTheme == THEME_CLASSIC);
            float bx = editMode ? moveRestX : moveBaseX;
            float by = editMode ? moveRestY : moveBaseY;
            float kx = editMode ? moveRestX : moveKnobX;
            float ky = editMode ? moveRestY : moveKnobY;

            if (classic) {
                fill.setColor(held ? 0x38101820 : 0x1E101820);
                stroke.setColor(autoSprintDown ? 0xF0FFAA33 : (held ? 0xD8FFFFFF : 0x66FFFFFF));
            } else {
                fill.setColor(held ? 0x3E11151C : 0x24101318);
                stroke.setColor(autoSprintDown ? 0xEEF0A842 : (held ? 0xC4DCE4EC : 0x608E9BA8));
            }
            c.drawCircle(bx, by, moveRadius, fill);
            c.drawCircle(bx, by, moveRadius, stroke);

            // Subtle top arc hint when pushing toward sprint (no "WASD" text clutter!)
            if (held && !autoSprintDown) {
                stroke.setColor(classic ? 0x55FFCC55 : 0x55E8A24A);
                tmpRect.set(bx - moveRadius, by - moveRadius, bx + moveRadius, by + moveRadius);
                c.drawArc(tmpRect, -125f, 70f, false, stroke);
            }

            if (classic) {
                fill.setColor(autoSprintDown ? 0xF0FFAA33 : (held ? 0xE638D4FF : 0x88FFFFFF));
            } else {
                fill.setColor(autoSprintDown ? 0xEEF0A842 : (held ? 0xCCE4ECF4 : 0x72C4CED8));
            }
            c.drawCircle(kx, ky, 19f * sc * stickScale, fill);

            if (autoSprintDown && !editMode) {
                subText.setTextSize(9f * sc);
                subText.setColor(classic ? 0xFFFFCC55 : 0xFFF2B85C);
                c.drawText("▲ " + L10n.t("БЕГ", "SPRINT"), bx, by - moveRadius - 6f * sc, subText);
            }

            if (editMode) {
                editPaint.setColor(editSelectedStick ? 0xFFFFB44C : 0x77CBD4DE);
                c.drawCircle(bx, by, moveRadius + 4f * sc, editPaint);
            }
        }

        // 3. Buttons
        boolean classic = (hudTheme == THEME_CLASSIC);
        for (Btn b : btns) {
            if (!editMode && hudHidden && b.style != ST_TOP) continue;
            boolean active = !editMode && (b.down
                || (b.vk == ACT_CURSOR_MODE && cursorMode)
                || (b.vk == ACT_HIDE_HUD && hudHidden));
            int bgColor, borderColor;
            if (classic) {
                switch (b.style) {
                    case ST_FIRE:
                        bgColor = active ? 0xE8FF3B30 : 0x7AD92B24;
                        borderColor = active ? 0xFFFFFFFF : 0xE6FF8078;
                        break;
                    case ST_TMD:
                        bgColor = active ? 0xD800C4FF : 0x480A4A66;
                        borderColor = active ? 0xFFFFFFFF : 0xCC48DCFF;
                        break;
                    case ST_HEAL:
                        bgColor = active ? 0xD82ECC71 : 0x48144D2E;
                        borderColor = active ? 0xFFFFFFFF : 0xCC58E695;
                        break;
                    case ST_TOP:
                        bgColor = active ? 0xCC1E88E5 : 0x6610141A;
                        borderColor = active ? 0xFFFFFFFF : 0x99FFFFFF;
                        break;
                    default:
                        bgColor = active ? 0xCCE24B4A : 0x4C141820;
                        borderColor = active ? 0xFFFFFFFF : 0xB8FFFFFF;
                        break;
                }
            } else {
                // Neutral Singularity obsidian/steel glass palette with warm TMD amber & subtle E99 accents
                switch (b.style) {
                    case ST_FIRE:
                        bgColor = active ? 0xDCE86A28 : 0x621F1713;
                        borderColor = active ? 0xFFFFFFFF : 0xCCE08E4A;
                        break;
                    case ST_TMD:
                        bgColor = active ? 0xCC2C9FB8 : 0x54111A20;
                        borderColor = active ? 0xFFFFFFFF : 0xAA68A6B8;
                        break;
                    case ST_HEAL:
                        bgColor = active ? 0xCC3C9B68 : 0x54131C17;
                        borderColor = active ? 0xFFFFFFFF : 0xAA6FA686;
                        break;
                    case ST_TOP:
                        bgColor = active ? 0xBCC97A2E : 0x5E0E1117;
                        borderColor = active ? 0xFFFFFFFF : 0x768E9BA8;
                        break;
                    default:
                        bgColor = active ? 0xCCD87A24 : 0x5412151C;
                        borderColor = active ? 0xFFFFE4BE : 0x8E9AA8B8;
                        break;
                }
            }
            fill.setColor(bgColor);
            stroke.setColor(borderColor);
            if (b.round) {
                float r = Math.min(b.rect.width(), b.rect.height()) / 2f;
                c.drawCircle(b.rect.centerX(), b.rect.centerY(), r, fill);
                c.drawCircle(b.rect.centerX(), b.rect.centerY(), r, stroke);
                if (editMode) {
                    editPaint.setColor(editSelectedBtn == b ? 0xFFFFB44C : 0x55CBD4DE);
                    c.drawCircle(b.rect.centerX(), b.rect.centerY(), r + 3.5f * sc, editPaint);
                }
            } else {
                float cr = 7f * sc * b.scale;
                c.drawRoundRect(b.rect, cr, cr, fill);
                c.drawRoundRect(b.rect, cr, cr, stroke);
                if (editMode) {
                    editPaint.setColor(editSelectedBtn == b ? 0xFFFFB44C : 0x55CBD4DE);
                    tmpRect.set(b.rect.left - 3f * sc, b.rect.top - 3f * sc,
                        b.rect.right + 3f * sc, b.rect.bottom + 3f * sc);
                    c.drawRoundRect(tmpRect, cr + 2f * sc, cr + 2f * sc, editPaint);
                }
            }

            String lbl = b.label;
            if (b.vk == ACT_CURSOR_MODE) lbl = cursorMode ? L10n.t("КУРСОР:ВКЛ", "CURSOR:ON") : L10n.t("КУРСОР", "CURSOR");
            else if (b.vk == ACT_HIDE_HUD) lbl = hudHidden ? L10n.t("ПОКАЗАТЬ", "SHOW") : L10n.t("СКРЫТЬ", "HIDE");

            float mainSz = (b.style == ST_TOP ? 8.3f : (b.round ? 10.6f : 9.6f)) * sc * b.scale;
            text.setTextSize(mainSz);
            text.setColor(active ? 0xFFFFFFFF : (classic ? 0xFFFFFFFF : 0xFFEAEFF5));
            if (b.sub != null) {
                c.drawText(lbl, b.rect.centerX(), b.rect.centerY() + 1f * sc * b.scale, text);
                subText.setTextSize(7.6f * sc * b.scale);
                subText.setColor(classic ? 0xCCDDDDDD : 0xA8C0CCD8);
                c.drawText(b.sub, b.rect.centerX(), b.rect.centerY() + 10.5f * sc * b.scale, subText);
            } else {
                c.drawText(lbl, b.rect.centerX(), b.rect.centerY() + mainSz * 0.36f, text);
            }
        }
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
