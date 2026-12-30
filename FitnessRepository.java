package com.nox.aukeyls02;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.DateFormat;
import java.util.Date;

/** Holds real readings only. Sample values live in the dashboard. */
final class FitnessRepository {
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("readings", 0); }

    static void saveBattery(Context c, int percent) {
        prefs(c).edit().putInt("battery", percent).putLong("batteryAt", System.currentTimeMillis()).apply();
    }

    static String battery(Context c) {
        int p = prefs(c).getInt("battery", -1);
        if (p < 0) return "Battery not read yet";
        return "Battery " + p + "% (read " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(prefs(c).getLong("batteryAt", 0))) + ")";
    }
}
