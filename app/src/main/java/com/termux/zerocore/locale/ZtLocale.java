package com.termux.zerocore.locale;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;

import java.util.Locale;

public final class ZtLocale {

    private static final String PREFS = "zt_locale";
    private static final String KEY_LANGUAGE = "language_tag";

    private ZtLocale() {
    }

    public static void apply(Context context, Locale locale) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_LANGUAGE, locale.toLanguageTag()).apply();
        applyToResources(context, locale);
    }

    public static Context wrap(Context base) {
        SharedPreferences prefs = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String tag = prefs.getString(KEY_LANGUAGE, null);
        if (tag == null || tag.isEmpty()) {
            return base;
        }
        Locale locale = Locale.forLanguageTag(tag);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocales(new LocaleList(locale));
        return base.createConfigurationContext(config);
    }

    private static void applyToResources(Context context, Locale locale) {
        Locale.setDefault(locale);
        Resources resources = context.getResources();
        Configuration config = new Configuration(resources.getConfiguration());
        config.setLocales(new LocaleList(locale));
        resources.updateConfiguration(config, resources.getDisplayMetrics());
    }
}
