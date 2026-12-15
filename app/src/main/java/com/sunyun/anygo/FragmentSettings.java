package com.sunyun.anygo;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.elvishew.xlog.XLog;
import com.sunyun.anygo.utils.GoUtils;

import java.util.Objects;

public class FragmentSettings extends PreferenceFragmentCompat {

    // Set a non-empty decimal EditTextPreference
    private void setupDecimalEditTextPreference(EditTextPreference preference) {
        if (preference != null) {
            preference.setSummaryProvider((Preference.SummaryProvider<EditTextPreference>) EditTextPreference::getText);
            preference.setOnBindEditTextListener(editText -> {
                editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_CLASS_NUMBER);
                editText.setSelection(editText.length());
            });
            preference.setOnPreferenceChangeListener((pref, newValue) -> {
                if (newValue.toString().trim().isEmpty()) {
                    GoUtils.DisplayToast(this.getContext(), getResources().getString(R.string.app_error_input_null));
                    return false;
                }
                return true;
            });
        }
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        // Load the preferences from an XML resource
        addPreferencesFromResource(R.xml.preferences_main);

        ListPreference pfJoystick = findPreference("setting_joystick_type");
        if (pfJoystick != null) {
            // 使用自定义 SummaryProvider
            pfJoystick.setSummaryProvider((Preference.SummaryProvider<ListPreference>) preference -> Objects.requireNonNull(preference.getEntry()));
            pfJoystick.setOnPreferenceChangeListener((preference, newValue) -> !newValue.toString().trim().isEmpty());
        }

        EditTextPreference pfWalk = findPreference("setting_walk");
        setupDecimalEditTextPreference(pfWalk);

        EditTextPreference pfRun = findPreference("setting_run");
        setupDecimalEditTextPreference(pfRun);

        EditTextPreference pfBike = findPreference("setting_bike");
        setupDecimalEditTextPreference(pfBike);

        EditTextPreference pfAltitude = findPreference("setting_altitude");
        setupDecimalEditTextPreference(pfAltitude);

        EditTextPreference pfLatOffset = findPreference("setting_lat_max_offset");
        setupDecimalEditTextPreference(pfLatOffset);

        EditTextPreference pfLonOffset = findPreference("setting_lon_max_offset");
        setupDecimalEditTextPreference(pfLonOffset);

        SwitchPreferenceCompat pLog = findPreference("setting_log_off");
        if (pLog != null) {
            pLog.setOnPreferenceChangeListener((preference, newValue) -> {
                if(((SwitchPreferenceCompat) preference).isChecked() != (Boolean) newValue) {
                    boolean logOff = Boolean.parseBoolean(newValue.toString());
                    GoApplication.setLogEnabled(!logOff);
                    return true;
                } else {
                    return false;
                }
            });
        }

        EditTextPreference pfPosHisValid = findPreference("setting_history_expiration");
        setupDecimalEditTextPreference(pfPosHisValid);

        EditTextPreference pfAmapKey = findPreference("setting_amap_key");
        if (pfAmapKey != null) {
            pfAmapKey.setSummaryProvider((Preference.SummaryProvider<EditTextPreference>) pref -> {
                String val = pref.getText();
                if (TextUtils.isEmpty(val) || val.trim().isEmpty()) {
                    return getString(R.string.setting_amap_key_default);
                }
                String t = val.trim();
                String masked = t.length() > 8
                        ? t.substring(0, 4) + "****" + t.substring(t.length() - 4)
                        : "****";
                return getString(R.string.setting_amap_key_configured) + " · " + masked;
            });
            pfAmapKey.setOnBindEditTextListener(editText -> {
                editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
                editText.setHint(R.string.setting_amap_key_default);
                editText.setSelection(editText.length());
            });
            pfAmapKey.setOnPreferenceChangeListener((preference, newValue) -> {
                Context ctx = getContext();
                if (ctx != null) {
                    String val = newValue == null ? "" : newValue.toString().trim();
                    if (!val.isEmpty()) {
                        com.amap.api.maps.MapsInitializer.setApiKey(val);
                        com.amap.api.location.AMapLocationClient.setApiKey(val);
                        com.amap.api.services.core.ServiceSettings.getInstance().setApiKey(val);
                    }
                    GoUtils.DisplayToast(ctx, getString(R.string.setting_amap_key_saved));
                }
                return true;
            });
        }

        Preference pfAmapSign = findPreference("setting_amap_sign_info");
        if (pfAmapSign != null) {
            Context ctx = getContext();
            if (ctx != null) {
                String pkg = ctx.getPackageName();
                String sha1 = GoUtils.getAppSignatureSha1(ctx);
                String summaryText = "包名: " + pkg + "\nSHA1: " + (sha1.isEmpty() ? "未获取到签名" : sha1);
                pfAmapSign.setSummary(summaryText);
                pfAmapSign.setOnPreferenceClickListener(pref -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("AMapSignInfo", summaryText));
                        GoUtils.DisplayToast(ctx, getString(R.string.setting_amap_sign_copied));
                    }
                    return true;
                });
            }
        }

        // 设置版本号
        String verName;
        verName = GoUtils.getVersionName(FragmentSettings.this.getContext());
        Preference pfVersion = findPreference("setting_version");
        if (pfVersion != null) {
            pfVersion.setSummary(verName);
        }
    }
}