/*
* Copyright (C) 2016 The OmniROM Project
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 2 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program. If not, see <http://www.gnu.org/licenses/>.
*
*/
package org.lineageos.settings.hbm;

import android.provider.Settings;
import android.content.Context;
import android.os.PowerManager;
import android.content.SharedPreferences;
import androidx.preference.Preference;
import androidx.preference.Preference.OnPreferenceChangeListener;
import androidx.preference.PreferenceManager;

import org.lineageos.settings.utils.FileUtils;

public class HBMModeSwitch implements OnPreferenceChangeListener {
    private static final String HBM = "/sys/class/drm/card0/card0-DSI-1/disp_param";
    private static final String BACKLIGHT = "/sys/class/backlight/panel0-backlight/brightness";
    private static final String SAVED_BRIGHTNESS = "hbm_saved_brightness";
    private static final String KEY_HBM = "hbm";
    private static final long HBM_ON_MASK = 0x10000L;
    private static final long HBM_OFF_MASK = 0xF0000L;
    private Context mContext;

    public HBMModeSwitch(Context context) {
        mContext = context;
    }

    public static String getHBM() {
        if (FileUtils.isFileWritable(HBM)) {
            return HBM;
        }
        return null;
    }

    public static String getBACKLIGHT() {
        if (FileUtils.isFileWritable(BACKLIGHT)) {
            return BACKLIGHT;
        }
        return null;
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        Boolean enabled = (Boolean) newValue;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(mContext);
        if (enabled) {
            int current = Settings.System.getInt(mContext.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, getMaxBrightnessSetting(mContext));
            if (!prefs.contains(SAVED_BRIGHTNESS)) {
                prefs.edit().putInt(SAVED_BRIGHTNESS, current).apply();
            }
            FileUtils.writeLine(getBACKLIGHT(), String.valueOf(getPanelMaxBrightness(mContext)));
            Settings.System.putInt(mContext.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, getMaxBrightnessSetting(mContext));
        }
        FileUtils.writeLine(getHBM(), enabled ? "0x10000" : "0xF0000");
        if (!enabled) {
            int saved = prefs.getInt(SAVED_BRIGHTNESS, -1);
            if (saved >= 0) {
                Settings.System.putInt(mContext.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS, saved);
                FileUtils.writeLine(getBACKLIGHT(), String.valueOf(saved * getPanelMaxBrightness(mContext) / getMaxBrightnessSetting(mContext)));
                prefs.edit().remove(SAVED_BRIGHTNESS).apply();
            }
        }
        return true;
    }

    // Real HBM state from disp_param mask, saved preference fallback
    public static boolean isEnabled(Context context) {
        String value = FileUtils.readOneLine(HBM);
        if (value != null) {
            try {
                String hex = value.trim();
                if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2);
                long mask = Long.parseLong(hex, 16);
                if (mask == HBM_ON_MASK) return true;
                if (mask == HBM_OFF_MASK) return false;
            } catch (NumberFormatException ignored) {}
        }
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(KEY_HBM, false);
    }

    // Panel backlight max from kernel, 2047 or 4095
    static int getPanelMaxBrightness(Context context) {
        String value = FileUtils.readOneLine(
                "/sys/class/backlight/panel0-backlight/max_brightness");
        if (value != null) {
            try {
                int max = Integer.parseInt(value.trim());
                if (max > 0) return max;
            } catch (NumberFormatException ignored) {}
        }
        return 2047;
    }

    // Framework brightness setting max, 255 on alioth
    static int getMaxBrightnessSetting(Context context) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        if (pm != null) {
            int max = pm.getMaximumScreenBrightnessSetting();
            if (max > 0) return max;
        }
        return 255;
    }
}
