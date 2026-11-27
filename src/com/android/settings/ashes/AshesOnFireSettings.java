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

import android.os.Bundle;
import android.os.SystemProperties;
import android.provider.Settings;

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

    private static final String KEY_GAMES_SPOOF = "persist.sys.pixelprops.games";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);

        bindSystemSwitch(Settings.System.VOLUME_ROCKER_WAKE, 0);
        bindSystemSwitch(Settings.System.VOLUME_PANEL_ON_LEFT, 0);
        bindSystemSwitch(Settings.System.DOUBLE_TAP_SLEEP_GESTURE, 1);
        bindSystemSwitch(Settings.System.NOTIFICATION_SOUND_VIB_SCREEN_ON, 1);
        bindSystemSwitch(Settings.System.NOTIFICATION_GUTS_KILL_APP_BUTTON, 0);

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
        SwitchPreference preference = findPreference(key);
        if (preference == null) return;
        preference.setChecked(Settings.System.getInt(getContentResolver(), key, defaultValue) != 0);
        preference.setOnPreferenceChangeListener((pref, value) -> {
            Settings.System.putInt(getContentResolver(), key, (Boolean) value ? 1 : 0);
            return true;
        });
    }

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.ashes_on_fire;
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.VIEW_UNKNOWN;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.ashes_on_fire);
}
