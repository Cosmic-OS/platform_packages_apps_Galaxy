/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy;

import android.os.Bundle;

/** Galaxy home page: every customization page, sorted into groups. */
public class GalaxySettings extends SettingsPreferenceFragment {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        addPreferencesFromResource(R.xml.galaxy_settings);
    }
}
