package org.singularity.android;

import android.content.SharedPreferences;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Singularity (UE3) Coalesced_*.bin graphics parameters & live overlay patcher.
 * Supports 3 base presets (0=Макс. FPS, 1=Баланс, 2=ПК Ультра) plus per-parameter manual overrides
 * stored in SharedPreferences and immediately applied to <user>/overlay/RvGame/CookedPC/Coalesced_*.bin.
 */
final class Ue3GfxConfig {
    private static final String TAG = "singularity_pc";
    static final String PREF_PREFIX = "ue3_";

    static final class BoolParam {
        final String id, title, descRu, descEn, section, key;
        final boolean numeric01; // true -> "1"/"0", false -> "True"/"False"
        final boolean[] presetDef; // [0=MaxFPS, 1=Balance, 2=Ultra]
        BoolParam(String id, String title, String descRu, String descEn, String section, String key, boolean numeric01,
                  boolean p0, boolean p1, boolean p2) {
            this.id = id; this.title = title; this.descRu = descRu; this.descEn = descEn;
            this.section = section; this.key = key; this.numeric01 = numeric01;
            this.presetDef = new boolean[] {p0, p1, p2};
        }
        String desc() { return L10n.t(descRu, descEn); }
    }

    static final class ChoiceParam {
        final String id, titleRu, titleEn, descRu, descEn, section, key;
        final String[] labels;
        final String[] values;
        final int[] presetIdx; // index in values for [0=MaxFPS, 1=Balance, 2=Ultra]
        ChoiceParam(String id, String titleRu, String titleEn, String descRu, String descEn, String section, String key,
                    String[] labels, String[] values, int i0, int i1, int i2) {
            this.id = id; this.titleRu = titleRu; this.titleEn = titleEn;
            this.descRu = descRu; this.descEn = descEn;
            this.section = section; this.key = key;
            this.labels = labels; this.values = values;
            this.presetIdx = new int[] {i0, i1, i2};
        }
        String title() { return L10n.t(titleRu, titleEn); }
        String desc() { return L10n.t(descRu, descEn); }
    }

    static final BoolParam[] BOOL_PARAMS = {
        new BoolParam("DynamicShadows", "DynamicShadows",
            "Динамические тени (сильно грузят GPU и CPU)", "Dynamic shadows (heavy GPU & CPU load)",
            "SystemSettings", "DynamicShadows", false, false, false, true),
        new BoolParam("LightEnvironmentShadows", "LightEnvironmentShadows",
            "Тени персонажей от окружения", "Character light-environment shadows",
            "SystemSettings", "LightEnvironmentShadows", false, false, true, true),
        new BoolParam("CompositeDynamicLights", "CompositeDynamicLights",
            "Упрощённый дин. свет (Вкл = быстрее)", "Composite dynamic lighting (ON = faster)",
            "SystemSettings", "CompositeDynamicLights", false, true, true, false),
        new BoolParam("bUseExponentialShadowMaps", "bUseExponentialShadowMaps",
            "Мягкие ESM-тени (7-проходный блюр)", "Soft ESM shadows (7-pass blur)",
            "SystemSettings", "bUseExponentialShadowMaps", false, false, false, true),
        new BoolParam("AllowShadowVolumes", "AllowShadowVolumes",
            "Объёмные тени (Shadow Volumes)", "Stencil shadow volumes",
            "Engine.Engine", "AllowShadowVolumes", false, false, false, true),
        new BoolParam("bEnableForegroundSelfShadowing", "ForegroundSelfShadowing",
            "Самозатенение оружия и рук", "Weapon & arms self-shadowing",
            "SystemSettings", "bEnableForegroundSelfShadowing", false, false, false, true),
        new BoolParam("bAllowBetterModulatedShadows", "BetterModulatedShadows",
            "Улучшенные модулированные тени", "Enhanced modulated shadows",
            "SystemSettings", "bAllowBetterModulatedShadows", false, false, false, true),
        new BoolParam("Distortion", "Distortion",
            "Искажения (дождь, тепло, стекло — лишний проход)", "Screen distortions (rain, heat, glass — extra pass)",
            "SystemSettings", "Distortion", false, false, true, true),
        new BoolParam("DropParticleDistortion", "DropParticleDistortion",
            "Убирать искажения частиц (Вкл = быстрее)", "Skip particle distortion (ON = faster)",
            "SystemSettings", "DropParticleDistortion", false, true, true, false),
        new BoolParam("FogVolumes", "FogVolumes",
            "Объёмный туман (Fog Volumes)", "Volumetric fog volumes",
            "SystemSettings", "FogVolumes", false, false, true, true),
        new BoolParam("DepthOfField", "DepthOfField",
            "Глубина резкости (размытие фона)", "Depth of field background blur",
            "SystemSettings", "DepthOfField", false, false, false, true),
        new BoolParam("MotionBlur", "MotionBlur",
            "Размытие в движении", "Camera & object motion blur",
            "SystemSettings", "MotionBlur", false, false, false, true),
        new BoolParam("Bloom", "Bloom",
            "Свечение источников света и столба энергии", "Light glow & E99 energy beam bloom",
            "SystemSettings", "Bloom", false, true, true, true),
        new BoolParam("UseHighQualityBloom", "UseHighQualityBloom",
            "Тяжёлый многопроходный HQ Bloom", "Heavy multi-pass high-quality bloom",
            "SystemSettings", "UseHighQualityBloom", false, false, false, true),
        new BoolParam("LensFlares", "LensFlares",
            "Блики объектива от ламп и столба", "Camera lens flares from lights",
            "SystemSettings", "LensFlares", false, false, true, true),
        new BoolParam("DynamicDecals", "DynamicDecals",
            "Динамические декали (следы пуль и крови)", "Dynamic decals (bullet holes & blood)",
            "SystemSettings", "DynamicDecals", false, false, true, true),
        new BoolParam("ParanoidDeviceLostChecking", "ParanoidDeviceLostChecking",
            "Лишние ~800k проверок D3D9/10с (Выкл = быстрее!)", "Extra ~800k D3D9 checks/10s (OFF = faster!)",
            "WinDrv.WindowsClient", "ParanoidDeviceLostChecking", true, false, false, false),
    };

    static final ChoiceParam[] CHOICE_PARAMS = {
        new ChoiceParam("DetailMode", "DetailMode", "DetailMode",
            "Детализация декораций и мелких объектов", "World props & small object detail level",
            "SystemSettings", "DetailMode",
            new String[] {"0", "1", "2"}, new String[] {"0", "1", "2"}, 1, 2, 2),
        new ChoiceParam("ESMFilterSamples", "ESMFilterSamples", "ESMFilterSamples",
            "Сэмплы фильтрации ESM-теней (если ESM Вкл)", "ESM shadow filter samples (when ESM is ON)",
            "SystemSettings", "ESMFilterSamples",
            new String[] {"1", "3", "5", "7"}, new String[] {"1", "3", "5", "7"}, 0, 1, 3),
        new ChoiceParam("MaxAnisotropy", "MaxAnisotropy", "MaxAnisotropy",
            "Анизотропная фильтрация текстур", "Anisotropic texture filtering level",
            "SystemSettings", "MaxAnisotropy",
            new String[] {"1", "2", "4", "8"}, new String[] {"1", "2", "4", "8"}, 1, 2, 3),
        new ChoiceParam("ParticleLODBias", "ParticleLODBias", "ParticleLODBias",
            "Упрощение частиц (выше = быстрее)", "Particle LOD simplification (higher = faster)",
            "SystemSettings", "ParticleLODBias",
            new String[] {"0", "1", "2"}, new String[] {"0", "1", "2"}, 1, 0, 0),
        new ChoiceParam("ParticlePercentage", "ParticlePercentage (%)", "ParticlePercentage (%)",
            "Процент отображаемых частиц дождя/дыма", "Percentage of rain & smoke particles rendered",
            "Engine.PhysicsLODVerticalEmitter", "ParticlePercentage",
            new String[] {"30", "60", "80", "100"}, new String[] {"30", "60", "80", "100"}, 1, 2, 3),
        new ChoiceParam("MaxDynamicChunkCount", "MaxDynamicChunkCount", "MaxDynamicChunkCount",
            "Макс. осколков стекла/разрушений PhysX", "Max PhysX glass & destruction chunks",
            "Engine.PhysicsLODVerticalDestructible", "MaxDynamicChunkCount",
            new String[] {"50", "150", "300", "1000"}, new String[] {"50", "150", "300", "1000"}, 1, 2, 3),
        new ChoiceParam("DebrisLifetime", "DebrisLifetime (сек)", "DebrisLifetime (sec)",
            "Время жизни осколков PhysX на полу", "PhysX debris lifetime on floor",
            "Engine.PhysicsLODVerticalDestructible", "DebrisLifetime",
            new String[] {"5", "10", "20", "60"}, new String[] {"5.0", "10.0", "20.0", "60.0"}, 1, 2, 3),
    };

    private static int clampPreset(int p) { return Math.max(0, Math.min(2, p)); }

    static boolean getBool(SharedPreferences prefs, BoolParam p) {
        int pr = clampPreset(prefs.getInt("gfxPreset", 0));
        return prefs.getBoolean(PREF_PREFIX + p.id, p.presetDef[pr]);
    }

    static int getChoiceIdx(SharedPreferences prefs, ChoiceParam p) {
        int pr = clampPreset(prefs.getInt("gfxPreset", 0));
        int idx = prefs.getInt(PREF_PREFIX + p.id, p.presetIdx[pr]);
        return Math.max(0, Math.min(p.values.length - 1, idx));
    }

    /** Resets all individual parameter overrides to the chosen preset's defaults. */
    static void applyPresetToPrefs(SharedPreferences prefs, int preset) {
        int pr = clampPreset(preset);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putInt("gfxPreset", pr);
        for (BoolParam p : BOOL_PARAMS) ed.putBoolean(PREF_PREFIX + p.id, p.presetDef[pr]);
        for (ChoiceParam p : CHOICE_PARAMS) ed.putInt(PREF_PREFIX + p.id, p.presetIdx[pr]);
        ed.apply();
    }

    /** Builds full Section|Key=Value;... spec from current preferences (preset + any manual tweaks). */
    static String buildSpec(SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder(1024);
        for (BoolParam p : BOOL_PARAMS) {
            boolean on = getBool(prefs, p);
            String v = p.numeric01 ? (on ? "1" : "0") : (on ? "True" : "False");
            if (sb.length() > 0) sb.append(';');
            sb.append(p.section).append('|').append(p.key).append('=').append(v);
            if ("DynamicDecals".equals(p.id)) {
                sb.append(";SystemSettings|UnbatchedDecals=").append(v);
                sb.append(";Engine.Engine|bDynamicDecalsEnabled=").append(v);
            }
        }
        for (ChoiceParam p : CHOICE_PARAMS) {
            int idx = getChoiceIdx(prefs, p);
            if (sb.length() > 0) sb.append(';');
            sb.append(p.section).append('|').append(p.key).append('=').append(p.values[idx]);
        }
        sb.append(";SystemSettings|StaticDecals=True");
        sb.append(";SystemSettings|AmbientOcclusion=False");
        sb.append(";SystemSettings|OneFrameThreadLag=True");
        sb.append(";Engine.GameEngine|bSmoothFrameRate=False");
        return sb.toString();
    }

    static final class PatchResult {
        final int filesPatched;
        final int keysPatched;
        final String lastFile;
        PatchResult(int filesPatched, int keysPatched, String lastFile) {
            this.filesPatched = filesPatched;
            this.keysPatched = keysPatched;
            this.lastFile = lastFile;
        }
    }

    /**
     * Patches <gameDir>/RvGame/CookedPC/Coalesced_*.bin into <userDir>/overlay/RvGame/CookedPC/
     * without touching original game files. Skips ResX/ResY to keep resolution scale intact.
     */
    static PatchResult patchCoalescedBins(File gameDir, File userDir, String spec) {
        if (gameDir == null || userDir == null || spec == null || spec.isEmpty())
            return new PatchResult(0, 0, null);
        File rvGame = SingularityPaths.findDirCI(gameDir, "RvGame");
        File cooked = rvGame != null ? SingularityPaths.findDirCI(rvGame, "CookedPC") : null;
        if (cooked == null || !cooked.isDirectory()) return new PatchResult(0, 0, null);

        Map<String, String> rules = new HashMap<>();
        for (String item : spec.split(";")) {
            int bar = item.indexOf('|'), eq = item.indexOf('=', bar + 1);
            if (bar < 0 || eq < 0) continue;
            String sec = item.substring(0, bar).trim().toLowerCase(Locale.ROOT);
            String key = item.substring(bar + 1, eq).trim().toLowerCase(Locale.ROOT);
            String val = item.substring(eq + 1).trim();
            if ("resx".equals(key) || "resy".equals(key)) continue;
            rules.put(sec + "|" + key, val);
        }
        if (rules.isEmpty()) return new PatchResult(0, 0, null);

        File[] files = cooked.listFiles();
        if (files == null) return new PatchResult(0, 0, null);
        File outDir = new File(new File(new File(userDir, "overlay"), "RvGame"), "CookedPC");
        int filesDone = 0, keysDone = 0;
        String lastName = null;

        for (File src : files) {
            if (!src.isFile()) continue;
            String name = src.getName();
            String low = name.toLowerCase(Locale.ROOT);
            if (!low.startsWith("coalesced_") || !low.endsWith(".bin")) continue;
            try {
                byte[] in = new byte[(int) src.length()];
                try (FileInputStream fis = new FileInputStream(src)) {
                    int off = 0;
                    while (off < in.length) {
                        int r = fis.read(in, off, in.length - off);
                        if (r <= 0) break;
                        off += r;
                    }
                    if (off != in.length) continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream(in.length + 4096);
                int[] pos = {0};
                int nFiles = readLe32(in, pos);
                if (nFiles <= 0 || nFiles > 1024) continue;
                writeLe32(out, nFiles);
                int patched = 0;
                boolean ok = true;
                for (int fi = 0; fi < nFiles && ok; fi++) {
                    String fName = copyFString(in, pos, out);
                    if (fName == null) { ok = false; break; }
                    int nSecs = readLe32(in, pos);
                    if (nSecs < 0 || nSecs > 100000) { ok = false; break; }
                    writeLe32(out, nSecs);
                    for (int si = 0; si < nSecs && ok; si++) {
                        String secName = copyFString(in, pos, out);
                        if (secName == null) { ok = false; break; }
                        String secLow = secName.trim().toLowerCase(Locale.ROOT);
                        int nKv = readLe32(in, pos);
                        if (nKv < 0 || nKv > 100000) { ok = false; break; }
                        writeLe32(out, nKv);
                        for (int ki = 0; ki < nKv && ok; ki++) {
                            String keyName = copyFString(in, pos, out);
                            if (keyName == null) { ok = false; break; }
                            String repl = rules.get(secLow + "|" + keyName.trim().toLowerCase(Locale.ROOT));
                            if (repl != null) {
                                if (!skipFString(in, pos)) { ok = false; break; }
                                writeFStringUtf16(out, repl);
                                patched++;
                            } else {
                                if (copyFString(in, pos, out) == null) { ok = false; break; }
                            }
                        }
                    }
                }
                if (ok && pos[0] == in.length && patched > 0) {
                    outDir.mkdirs();
                    File dst = new File(outDir, name);
                    File tmp = new File(outDir, name + ".tmp");
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        out.writeTo(fos);
                    }
                    if (dst.exists()) dst.delete();
                    if (!tmp.renameTo(dst)) {
                        try (FileOutputStream fos = new FileOutputStream(dst)) { out.writeTo(fos); }
                        tmp.delete();
                    }
                    filesDone++;
                    keysDone = patched;
                    lastName = name;
                    Log.i(TAG, "Patched UE3 Coalesced: " + name + " (" + patched + " keys) -> " + dst.getAbsolutePath());
                } else {
                    Log.w(TAG, "Coalesced parse mismatch for " + name + " ok=" + ok + " pos=" + pos[0] + "/" + in.length + " patched=" + patched);
                }
            } catch (Throwable e) {
                Log.w(TAG, "patchCoalescedBins failed for " + src + ": " + e);
            }
        }
        return new PatchResult(filesDone, keysDone, lastName);
    }

    private static int readLe32(byte[] b, int[] pos) {
        int p = pos[0];
        if (p + 4 > b.length) return Integer.MIN_VALUE;
        pos[0] = p + 4;
        return (b[p] & 0xFF) | ((b[p + 1] & 0xFF) << 8) | ((b[p + 2] & 0xFF) << 16) | ((b[p + 3] & 0xFF) << 24);
    }

    private static void writeLe32(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static boolean skipFString(byte[] b, int[] pos) {
        int n = readLe32(b, pos);
        if (n == Integer.MIN_VALUE) return false;
        int bytes = n < 0 ? (-n) * 2 : n;
        if (bytes < 0 || pos[0] + bytes > b.length) return false;
        pos[0] += bytes;
        return true;
    }

    private static String copyFString(byte[] b, int[] pos, ByteArrayOutputStream out) {
        int start = pos[0];
        int n = readLe32(b, pos);
        if (n == Integer.MIN_VALUE) return null;
        if (n == 0) {
            writeLe32(out, 0);
            return "";
        }
        int bytes = n < 0 ? (-n) * 2 : n;
        if (bytes < 0 || pos[0] + bytes > b.length) return null;
        String s;
        try {
            if (n < 0) {
                int len = (-n) > 0 ? (-n - 1) * 2 : 0;
                s = new String(b, pos[0], len, "UTF-16LE");
            } else {
                int len = n > 0 ? (n - 1) : 0;
                s = new String(b, pos[0], len, "ISO-8859-1");
            }
        } catch (Exception e) {
            return null;
        }
        pos[0] += bytes;
        out.write(b, start, pos[0] - start);
        return s;
    }

    private static void writeFStringUtf16(ByteArrayOutputStream out, String s) {
        int chars = s.length() + 1;
        writeLe32(out, -chars);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            out.write(c & 0xFF);
            out.write((c >>> 8) & 0xFF);
        }
        out.write(0);
        out.write(0);
    }
}
