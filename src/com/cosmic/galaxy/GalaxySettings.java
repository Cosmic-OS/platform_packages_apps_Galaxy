/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy;

import android.os.Bundle;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

/** Galaxy home page: every customization page, sorted into groups. */
public class GalaxySettings extends SettingsPreferenceFragment {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.galaxy_settings);
    }

    @Override
    public void onResume() {
        super.onResume();
        hideEmptyGroups();
    }

    // pages the device does not support remove themselves
    private void hideEmptyGroups() {
        final PreferenceScreen screen = getPreferenceScreen();
        for (int i = 0; i < screen.getPreferenceCount(); i++) {
            final Preference group = screen.getPreference(i);
            if (group instanceof PreferenceCategory) {
                group.setVisible(((PreferenceCategory) group).getPreferenceCount() > 0);
            }
        }
    }
}
