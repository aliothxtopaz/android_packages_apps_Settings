/*
 * Copyright (C) 2026 The Ashes Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.ashes;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemProperties;
import android.provider.Settings;
import android.util.Log;

import androidx.preference.Preference;
import androidx.preference.SwitchPreference;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

/**
 * "Ashes on Fire": device tweaks ported/adapted from VoltageOS Powerhub and other ROMs.
 */
@SearchIndexable
public class AshesOnFireSettings extends SettingsPreferenceFragment {

    private static final String TAG = "AshesOnFire";
    private static final String KEY_GAMES_SPOOF = "persist.sys.pixelprops.games";
    private static final String KEY_OMNIJAWS_SETTINGS = "omnijaws_settings";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Use addPreferencesFromResource() like the other custom screens in this tree;
        // overriding getPreferenceScreenResId() leaves the screen empty here.
        addPreferencesFromResource(R.xml.ashes_on_fire);
        Log.i(TAG, "Ashes on Fire created");

        bindSystemSwitch(Settings.System.VOLUME_ROCKER_WAKE, 0);
        bindSystemSwitch(Settings.System.DOUBLE_TAP_SLEEP_GESTURE, 1);
        bindSystemSwitch(Settings.System.DOUBLE_TAP_SLEEP_LOCKSCREEN, 0);
        bindSystemSwitch(Settings.System.QS_SPLIT_SHADE, 0);
        bindSystemSwitch(Settings.System.HIDE_SCREEN_CAPTURE_STATUS, 0);
        bindSystemSwitch(Settings.System.NOTIFICATION_SOUND_VIB_SCREEN_ON, 1, true);
        bindSystemSwitch(Settings.System.COMPACT_HEADS_UP, 0);
        bindSystemSwitch(Settings.System.HAPTIC_QS_PULLDOWN, 0);
        bindSystemSwitch(Settings.System.HAPTIC_VOLUME, 0);
        bindSystemSwitch(Settings.System.HAPTIC_BRIGHTNESS, 0);
        bindSecureSwitch(Settings.Secure.LOCK_SCREEN_WEATHER_ENABLED, 1);
        bindWeatherSettings();

        SwitchPreference games = findPreference(KEY_GAMES_SPOOF);
        if (games != null) {
            games.setChecked(SystemProperties.getBoolean(KEY_GAMES_SPOOF, false));
            games.setOnPreferenceChangeListener((preference, value) -> {
                SystemProperties.set(KEY_GAMES_SPOOF, value.toString());
                return true;
            });
        }
    }

    private void bindSystemSwitch(String key, int defaultValue) {
        bindSystemSwitch(key, defaultValue, false);
    }

    /**
     * @param inverted the key stores the opposite of what the switch label means
     *                 (e.g. NOTIFICATION_SOUND_VIB_SCREEN_ON is "keep alerting while
     *                 the screen is on", while the row is "alert only when it is off").
     */
    private void bindSystemSwitch(String key, int defaultValue, boolean inverted) {
        SwitchPreference preference = findPreference(key);
        if (preference == null) {
            Log.w(TAG, "Missing preference " + key);
            return;
        }
        preference.setChecked((Settings.System.getInt(getContentResolver(), key, defaultValue) != 0)
                != inverted);
        preference.setOnPreferenceChangeListener((pref, value) -> {
            final int stored = ((Boolean) value != inverted) ? 1 : 0;
            Settings.System.putInt(getContentResolver(), key, stored);
            return true;
        });
    }

    private void bindSecureSwitch(String key, int defaultValue) {
        SwitchPreference preference = findPreference(key);
        if (preference == null) {
            Log.w(TAG, "Missing preference " + key);
            return;
        }
        preference.setChecked(Settings.Secure.getInt(getContentResolver(), key, defaultValue) != 0);
        preference.setOnPreferenceChangeListener((pref, value) -> {
            Settings.Secure.putInt(getContentResolver(), key, (Boolean) value ? 1 : 0);
            return true;
        });
    }

    private void bindWeatherSettings() {
        Preference preference = findPreference(KEY_OMNIJAWS_SETTINGS);
        if (preference == null) {
            return;
        }
        Intent intent = new Intent().setComponent(new ComponentName(
                "org.omnirom.omnijaws", "org.omnirom.omnijaws.SettingsActivity"));
        if (getContext().getPackageManager().resolveActivity(intent, 0) == null) {
            preference.setVisible(false);
            return;
        }
        preference.setOnPreferenceClickListener(pref -> {
            startActivity(intent);
            return true;
        });
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.VIEW_UNKNOWN;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.ashes_on_fire);
}
