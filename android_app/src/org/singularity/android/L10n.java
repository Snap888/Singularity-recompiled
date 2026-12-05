package org.singularity.android;

import java.util.Locale;

/**
 * Automatic Russian / English localization based on the device's system language.
 * Uses Russian for ru/be/uk locales and crisp English for everything else.
 */
final class L10n {
    private L10n() {}

    static boolean isRu() {
        String lang = Locale.getDefault().getLanguage();
        return "ru".equalsIgnoreCase(lang) || "be".equalsIgnoreCase(lang) || "uk".equalsIgnoreCase(lang);
    }

    static String t(String ru, String en) {
        return isRu() ? ru : en;
    }

    static String[] ta(String[] ru, String[] en) {
        return isRu() ? ru : en;
    }
}
