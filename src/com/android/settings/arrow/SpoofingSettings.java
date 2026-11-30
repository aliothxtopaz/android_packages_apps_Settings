/*
 * Copyright (C) 2023-2024 the risingOS Android Project
 * Copyright (C) 2024 the Arrow Extended Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.arrow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemProperties;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;

import com.android.internal.logging.nano.MetricsProto;
import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;
import com.android.settings.search.BaseSearchIndexProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;

public class SpoofingSettings extends SettingsPreferenceFragment
        implements Preference.OnPreferenceChangeListener {

    public static final String TAG = "SpoofingSettings";

    private static final String SYS_PROP_OPTIONS = "persist.sys.pixelprops.all";
    private static final String SYS_GMS_SPOOF = "persist.sys.pixelprops.gms";
    private static final String SYS_GOOGLE_SPOOF = "persist.sys.pixelprops.google";
    private static final String SYS_GPHOTOS_SPOOF = "persist.sys.pixelprops.gphotos";
    private static final String SYS_PER_APP_ENABLED = "persist.sys.perapp.enabled";

    private static final String KEY_PIF_JSON_FILE_LOADER = "pif_json_file_loader";
    private static final String KEY_PER_APP_PROPS_JSON_LOADER = "per_app_props_json_loader";
    private static final String KEY_UPDATE_JSON_BUTTON = "update_pif_json";
    private static final String KEY_SHOW_PIF_PROPERTIES = "show_pif_properties";
    private static final String KEY_KEYBOX = "keybox_data_setting";

    private static final String PIHOOKS_PREFIX = "persist.sys.pihooks_";
    private static final String PER_APP_PREFIX = "persist.sys.per_app_props.";

    private final Handler mHandler = new Handler();

    private KeyboxDataPreference mKeyboxDataPreference;
    private ActivityResultLauncher<Intent> mKeyboxFilePicker;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.spoofing_prefs);

        mKeyboxFilePicker = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && mKeyboxDataPreference != null) {
                        Intent data = result.getData();
                        if (data != null) {
                            mKeyboxDataPreference.handleFileSelected(data.getData());
                        }
                    }
                });

        bindSwitch(SYS_PROP_OPTIONS);
        bindSwitch(SYS_GMS_SPOOF);
        bindSwitch(SYS_GOOGLE_SPOOF);
        bindSwitch(SYS_GPHOTOS_SPOOF);
        bindSwitch(SYS_PER_APP_ENABLED);

        mKeyboxDataPreference = (KeyboxDataPreference) findPreference(KEY_KEYBOX);
        if (mKeyboxDataPreference != null) {
            mKeyboxDataPreference.setFilePickerLauncher(mKeyboxFilePicker);
        }

        bindClick(KEY_PIF_JSON_FILE_LOADER, () -> {
            openJsonFile(10001);
            return true;
        });
        bindClick(KEY_PER_APP_PROPS_JSON_LOADER, () -> {
            openJsonFile(10002);
            return true;
        });
        bindClick(KEY_UPDATE_JSON_BUTTON, () -> {
            updatePropertiesFromUrl();
            return true;
        });
        bindClick(KEY_SHOW_PIF_PROPERTIES, () -> {
            showPropertiesDialog();
            return true;
        });
    }

    private void bindSwitch(String key) {
        SwitchPreference pref = findPreference(key);
        if (pref == null) return;
        pref.setChecked(SystemProperties.getBoolean(key, true));
        pref.setOnPreferenceChangeListener(this);
    }

    private void bindClick(String key, ClickAction action) {
        Preference pref = findPreference(key);
        if (pref == null) return;
        pref.setOnPreferenceClickListener(p -> action.onClick());
    }

    private interface ClickAction {
        boolean onClick();
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        boolean enabled = (Boolean) newValue;
        String key = preference.getKey();

        if (SYS_GPHOTOS_SPOOF.equals(key)) {
            SystemProperties.set(key, enabled ? "true" : "false");
            restartProcess("com.google.android.apps.photos");
            return true;
        }

        SystemProperties.set(key, enabled ? "true" : "false");
        showRebootDialog();
        return true;
    }

    private void openJsonFile(int requestCode) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/json");
        startActivityForResult(intent, requestCode);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;

        if (requestCode == 10001) {
            loadPifJson(uri);
        } else if (requestCode == 10002) {
            loadPerAppSpoofingJson(uri);
        }
    }

    private static final String[] KNOWN_PIF_KEYS = {
            "BRAND", "DEVICE", "MANUFACTURER", "MODEL", "PRODUCT", "FINGERPRINT",
            "ID", "INCREMENTAL", "HARDWARE", "RELEASE", "SECURITY_PATCH",
            "DEVICE_INITIAL_SDK_INT", "FIRST_API_LEVEL", "SDK_INT", "TAGS", "TYPE"
    };

    private void showPropertiesDialog() {
        StringBuilder properties = new StringBuilder();
        try {
            JSONObject jsonObject = new JSONObject();
            for (String key : KNOWN_PIF_KEYS) {
                String value = SystemProperties.get(PIHOOKS_PREFIX + key, null);
                if (value != null && !value.isEmpty()) {
                    jsonObject.put(key, value);
                }
            }
            properties.append(jsonObject.toString(4));
        } catch (Exception e) {
            Log.e(TAG, "Error creating JSON from properties", e);
        }
        new AlertDialog.Builder(getContext())
                .setTitle(R.string.show_pif_properties_title)
                .setMessage(properties.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void updatePropertiesFromUrl() {
        new Thread(() -> {
            try {
                URL url = new URL("https://raw.githubusercontent.com/Lunaris-CLO/"
                        + "vendor_certification/refs/heads/15/gms_certified_props.json");
                HttpURLConnection urlConnection = (HttpURLConnection) url.openConnection();
                try (InputStream inputStream = urlConnection.getInputStream()) {
                    applyPifJson(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
                } finally {
                    urlConnection.disconnect();
                }
                mHandler.post(() -> Toast.makeText(getContext(), "PIF JSON updated.",
                        Toast.LENGTH_LONG).show());
                mHandler.postDelayed(this::showRebootDialog, 1250);
            } catch (Exception e) {
                Log.e(TAG, "Error downloading JSON or setting properties", e);
                mHandler.post(() -> Toast.makeText(getContext(), "Failed to update PIF JSON.",
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void loadPifJson(Uri uri) {
        try (InputStream inputStream = getActivity().getContentResolver().openInputStream(uri)) {
            if (inputStream != null) {
                applyPifJson(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading PIF JSON or setting properties", e);
        }
        mHandler.postDelayed(this::showRebootDialog, 1250);
    }

    private static final String[] LEGACY_VERSION_PIF_KEYS = {
            "VERSION.DEVICE_INITIAL_SDK_INT", "VERSION.RELEASE", "VERSION.SECURITY_PATCH",
            "VERSION.INCREMENTAL", "VERSION.SDK_INT"
    };

    private void applyPifJson(String json) throws Exception {
        for (String key : KNOWN_PIF_KEYS) {
            SystemProperties.set(PIHOOKS_PREFIX + key, "");
        }
        for (String key : LEGACY_VERSION_PIF_KEYS) {
            SystemProperties.set(PIHOOKS_PREFIX + key, "");
        }
        JSONObject jsonObject = new JSONObject(json);
        for (Iterator<String> it = jsonObject.keys(); it.hasNext(); ) {
            String key = it.next();
            String value = jsonObject.getString(key);
            SystemProperties.set(PIHOOKS_PREFIX + key, value);
            // Accept the VERSION.-prefixed form used by the certification JSON.
            if (key.startsWith("VERSION.")) {
                SystemProperties.set(PIHOOKS_PREFIX + key.substring("VERSION.".length()), value);
            } else if ("FIRST_API_LEVEL".equals(key)
                    && !jsonObject.has("DEVICE_INITIAL_SDK_INT")) {
                SystemProperties.set(PIHOOKS_PREFIX + "DEVICE_INITIAL_SDK_INT", value);
            } else if ("DEVICE_INITIAL_SDK_INT".equals(key)
                    && !jsonObject.has("FIRST_API_LEVEL")) {
                SystemProperties.set(PIHOOKS_PREFIX + "FIRST_API_LEVEL", value);
            }
        }
    }

    private void loadPerAppSpoofingJson(Uri uri) {
        try (InputStream inputStream = getActivity().getContentResolver().openInputStream(uri)) {
            if (inputStream != null) {
                JSONObject jsonObject =
                        new JSONObject(new String(inputStream.readAllBytes(), StandardCharsets.UTF_8));
                for (Iterator<String> it = jsonObject.keys(); it.hasNext(); ) {
                    String key = it.next();
                    if (!key.startsWith("PACKAGES_") || key.endsWith("_DEVICE")) continue;
                    String deviceKey = key + "_DEVICE";
                    if (!jsonObject.has(deviceKey)) continue;

                    JSONObject deviceProps = jsonObject.getJSONObject(deviceKey);
                    JSONArray packages = jsonObject.getJSONArray(key);
                    for (int i = 0; i < packages.length(); i++) {
                        setPerAppProps(packages.getString(i), deviceProps);
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading per-app props JSON", e);
        }
        mHandler.postDelayed(this::showRebootDialog, 1250);
    }

    private void setPerAppProps(String packageName, JSONObject deviceProps) throws Exception {
        for (Iterator<String> it = deviceProps.keys(); it.hasNext(); ) {
            String key = it.next();
            SystemProperties.set(PER_APP_PREFIX + packageName + "." + key,
                    deviceProps.getString(key));
        }
    }

    private void showRebootDialog() {
        new AlertDialog.Builder(getContext())
                .setTitle(R.string.reboot_dialog_title)
                .setMessage(R.string.reboot_dialog_message)
                .setPositiveButton(R.string.reboot_dialog_confirm, (d, w) -> {
                    PowerManager pm = getContext().getSystemService(PowerManager.class);
                    pm.reboot(null);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void restartProcess(String packageName) {
        try {
            android.app.ActivityManager am =
                    getContext().getSystemService(android.app.ActivityManager.class);
            am.forceStopPackage(packageName);
        } catch (Exception e) {
            Log.e(TAG, "Failed to restart " + packageName, e);
        }
    }

    @Override
    public int getMetricsCategory() {
        return MetricsProto.MetricsEvent.VIEW_UNKNOWN;
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.spoofing_prefs) {

                @Override
                public List<String> getNonIndexableKeys(Context context) {
                    return super.getNonIndexableKeys(context);
                }
            };
}