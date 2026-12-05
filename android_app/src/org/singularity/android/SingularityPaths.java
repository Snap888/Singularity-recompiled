package org.singularity.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/**
 * Manages Singularity game directory discovery (/sdcard/Games/Singularity by default,
 * plus SAF folder picker for any location) and fast PE32 rebasing of companion DLLs.
 */
final class SingularityPaths {
    static final String PREF_GAME_DIR = "gameDir";

    /** Bundled non-game redistributables inside assets/pcdeps/. */
    static final String[][] BUNDLED_DEPS = {
        {"msvcr90.dll", "msvcr90.dll"},
        {"msvcp90.dll", "msvcp90.dll"},
        {"msvcr80.dll", "msvcr80.dll"},
        {"PhysXLoader.dll", "rebased/PhysXLoader.dll"},
        {"PhysXCore.dll", "rebased/PhysXCore.dll"},
        {"PhysXCooking.dll", "rebased/PhysXCooking.dll"},
    };

    /** Game DLLs from <gameDir>/Binaries/ rebased to exact lifted ImageBases. */
    static final Object[][] GAME_REBASE = {
        {"NxCooking.dll",       0x23000000},
        {"PhysXExtensions.dll", 0x24000000},
        {"ogg.dll",             0x26000000},
        {"vorbis.dll",          0x27000000},
        {"vorbisfile.dll",      0x28000000},
        {"binkw32.dll",         0x2B000000},
    };

    static File defaultGameDir() {
        return new File(Environment.getExternalStorageDirectory(), "Games/Singularity");
    }

    static boolean hasStoragePermission(Context c) {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
            == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static boolean isValidGameDir(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        return findFileCI(new File(dir, "Binaries"), "Singularity.exe") != null
            && findDirCI(dir, "RvGame") != null;
    }

    static File findFileCI(File dir, String name) {
        if (dir == null || !dir.isDirectory()) return null;
        File exact = new File(dir, name);
        if (exact.isFile()) return exact;
        File[] list = dir.listFiles();
        if (list != null) {
            for (File f : list) if (f.isFile() && f.getName().equalsIgnoreCase(name)) return f;
        }
        return null;
    }

    static File findDirCI(File dir, String name) {
        if (dir == null || !dir.isDirectory()) return null;
        File exact = new File(dir, name);
        if (exact.isDirectory()) return exact;
        File[] list = dir.listFiles();
        if (list != null) {
            for (File f : list) if (f.isDirectory() && f.getName().equalsIgnoreCase(name)) return f;
        }
        return null;
    }

    /** Returns saved path or auto-detects from common locations (preferring /sdcard/Games/Singularity). */
    static File resolveGameDir(SharedPreferences prefs) {
        String saved = prefs.getString(PREF_GAME_DIR, null);
        if (saved != null && !saved.isEmpty()) {
            File f = new File(saved);
            if (isValidGameDir(f)) return f;
        }
        File ext = Environment.getExternalStorageDirectory();
        File[] candidates = {
            new File(ext, "Games/Singularity"),
            new File(ext, "Singularity"),
            new File(ext, "Download/Singularity"),
            new File(ext, "Games/Singularity (2010)"),
        };
        for (File c : candidates) {
            if (isValidGameDir(c)) {
                prefs.edit().putString(PREF_GAME_DIR, c.getAbsolutePath()).apply();
                return c;
            }
        }
        return saved != null && !saved.isEmpty() ? new File(saved) : defaultGameDir();
    }

    /** Converts a SAF document tree URI (from ACTION_OPEN_DOCUMENT_TREE) into a real filesystem path. */
    static String treeUriToPath(Uri treeUri) {
        if (treeUri == null) return null;
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId == null) return null;
            int colon = docId.indexOf(':');
            String vol = colon >= 0 ? docId.substring(0, colon) : docId;
            String rel = colon >= 0 ? docId.substring(colon + 1) : "";
            if ("primary".equalsIgnoreCase(vol)) {
                File base = Environment.getExternalStorageDirectory();
                return rel.isEmpty() ? base.getAbsolutePath() : new File(base, rel).getAbsolutePath();
            }
            File extVol = new File("/storage/" + vol);
            if (extVol.isDirectory()) {
                return rel.isEmpty() ? extVol.getAbsolutePath() : new File(extVol, rel).getAbsolutePath();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** Unpacks bundled CRT/PhysX DLLs and rebases the 6 game DLLs into depsDir. */
    static void prepareDeps(Context c, File gameDir, File depsDir) throws IOException {
        File rebasedDir = new File(depsDir, "rebased");
        if (!rebasedDir.isDirectory() && !rebasedDir.mkdirs()) {
            throw new IOException(L10n.t("Не удалось создать ", "Failed to create ") + rebasedDir);
        }
        for (String[] item : BUNDLED_DEPS) {
            File dst = new File(depsDir, item[1]);
            dst.getParentFile().mkdirs();
            try (InputStream in = c.getAssets().open("pcdeps/" + item[0])) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] tmp = new byte[1 << 16];
                int n;
                while ((n = in.read(tmp)) > 0) buf.write(tmp, 0, n);
                byte[] data = buf.toByteArray();
                if (!dst.isFile() || dst.length() != data.length) {
                    Files.write(dst.toPath(), data);
                }
            }
        }
        File binDir = findDirCI(gameDir, "Binaries");
        if (binDir == null) throw new IOException(L10n.t("Не найдена папка Binaries в ", "Binaries folder not found in ") + gameDir);
        for (Object[] spec : GAME_REBASE) {
            String name = (String) spec[0];
            int newBase = (Integer) spec[1];
            File src = findFileCI(binDir, name);
            if (src == null) throw new IOException(L10n.t("Не найден файл ", "Missing file ") + name + L10n.t(" в ", " in ") + binDir);
            File dst = new File(rebasedDir, name);
            if (dst.isFile() && dst.length() == src.length()) continue;
            byte[] raw = Files.readAllBytes(src.toPath());
            byte[] out = rebasePe32(raw, newBase);
            Files.write(dst.toPath(), out);
        }
    }

    static byte[] rebasePe32(byte[] file, int newBase) {
        byte[] out = file.clone();
        ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        int pe = b.getInt(0x3C), sections = b.getShort(pe + 6) & 0xFFFF, optSize = b.getShort(pe + 20) & 0xFFFF;
        int opt = pe + 24, table = opt + optSize, delta = newBase - b.getInt(opt + 28);
        int rva = b.getInt(opt + 96 + 5 * 8), size = b.getInt(opt + 96 + 5 * 8 + 4);
        int p = rvaOffset(b, table, sections, rva, 8), end = p + size;
        while (p >= 0 && p + 8 <= end) {
            int page = b.getInt(p), block = b.getInt(p + 4);
            if (block < 8) break;
            for (int e = p + 8; e < p + block; e += 2) {
                int entry = b.getShort(e) & 0xFFFF;
                if (entry >> 12 != 3) continue;
                int site = rvaOffset(b, table, sections, page + (entry & 0xFFF), 4);
                if (site >= 0) b.putInt(site, b.getInt(site) + delta);
            }
            p += block;
        }
        b.putInt(opt + 28, newBase);
        return out;
    }

    private static int rvaOffset(ByteBuffer b, int table, int sections, int rva, int bytes) {
        for (int i = 0; i < sections; ++i) {
            int s = table + 40 * i, vsize = b.getInt(s + 8), va = b.getInt(s + 12), raw = b.getInt(s + 16), off = b.getInt(s + 20);
            if (rva >= va && rva < va + Math.max(vsize, raw)) return rva - va + bytes > raw ? -1 : off + rva - va;
        }
        return -1;
    }
}
