/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.planets

import android.content.ContentResolver
import android.hardware.display.AmbientDisplayConfiguration
import android.os.BatteryManager
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat

import app.cosmic.pages.ChoicePreference
import app.cosmic.world.PhoneChoices
import app.cosmic.world.PhoneTheme

import com.android.settingslib.fuelgauge.BatteryUtils
import com.android.settingslib.widget.SliderPreference

import com.cosmic.galaxy.R
import com.cosmic.galaxy.SettingsPreferenceFragment
import com.cosmic.galaxy.utils.DeviceUtils

import lineageos.providers.LineageSettings

/** A page that is a planet of Galaxy. */
abstract class PlanetPage(private val settings: Int) : SettingsPreferenceFragment() {
    protected val resolver: ContentResolver get() = requireContext().contentResolver

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        addPreferencesFromResource(settings)
        prepare()
    }

    /** Shows what is chosen now. It may have been changed elsewhere since. */
    override fun onResume() {
        super.onResume()
        read()
    }

    protected open fun prepare() = Unit
    protected open fun read() = Unit

    protected fun <T : Preference> of(key: String): T = findPreference<T>(key)!!

    protected fun drop(key: String) {
        findPreference<Preference>(key)?.let { it.parent?.removePreference(it) }
    }

    protected fun choice(key: String, onChoose: (String) -> Unit) = of<ChoicePreference>(key).setOnPreferenceChangeListener { _, value ->
        onChoose(value as String)
        true
    }

    protected fun switch(key: String, onSwitch: (Boolean) -> Unit) = of<SwitchPreferenceCompat>(key).setOnPreferenceChangeListener { _, value ->
        onSwitch(value as Boolean)
        true
    }

    protected fun change(how: (PhoneChoices) -> PhoneChoices) = PhoneChoices.change(resolver, how)
    protected val choices get() = PhoneChoices.read(resolver)
}

/** How the phone looks, locked and unlocked. */
class AtmosphereSettings : PlanetPage(R.xml.planet_atmosphere) {
    override fun prepare() {
        of<SliderPreference>("glass").apply {
            min = 0
            max = 20
            setUpdatesContinuously(false)
            setOnPreferenceChangeListener { _, value ->
                PhoneTheme.askLook(resolver, glass = (value as Int) / 20f)
                true
            }
        }
        // SystemUI sees to it when the theme is to decide.
        switch("night") { on -> change { it.copy(nightOfTheme = on) } }
        choice("motion") { PhoneTheme.askLook(resolver, motion = PhoneTheme.Motion.valueOf(it)) }
        choice("letters") { PhoneTheme.askLook(resolver, plain = it == "plain") }
        switch("solid") {
            PhoneTheme.askLook(resolver, solid = it)
            of<SliderPreference>("glass").isEnabled = !it
        }
        if (!AmbientDisplayConfiguration(requireContext()).alwaysOnAvailableForUser(UserHandle.myUserId())) {
            drop("always_on")
            drop("lock_aod")
        } else {
            switch("always_on") { on ->
                Settings.Secure.putInt(resolver, Settings.Secure.DOZE_ALWAYS_ON, if (on) 1 else 0)
                of<Preference>("lock_aod").isEnabled = on
            }
        }
        switch("charging") { on -> change { it.copy(chargingSky = on) } }
        LockShortcuts(requireContext()).fill(listOf(of("shortcut_start"), of("shortcut_end")))
    }

    override fun read() {
        val theme = PhoneTheme.read(resolver)
        of<SliderPreference>("glass").apply {
            value = Math.round(theme.glass * 20)
            isEnabled = !theme.solid
        }
        of<SwitchPreferenceCompat>("night").isChecked = choices.nightOfTheme
        of<ChoicePreference>("motion").value = theme.motion.name
        of<ChoicePreference>("letters").value = if (theme.plain) "plain" else "theme"
        of<SwitchPreferenceCompat>("solid").isChecked = theme.solid
        findPreference<SwitchPreferenceCompat>("always_on")?.let {
            it.isChecked = AmbientDisplayConfiguration(requireContext()).alwaysOnEnabled(UserHandle.myUserId())
            of<Preference>("lock_aod").isEnabled = it.isChecked
        }
        of<SwitchPreferenceCompat>("charging").isChecked = choices.chargingSky
    }
}

/** The line at the top of every screen. */
class HorizonSettings : PlanetPage(R.xml.planet_horizon) {
    override fun prepare() {
        keep("clock", LineageSettings.System.STATUS_BAR_CLOCK)
        keep("am_pm", LineageSettings.System.STATUS_BAR_AM_PM)
        keep("battery", LineageSettings.System.STATUS_BAR_BATTERY_STYLE) { fitPercent(it) }
        keep("percent", LineageSettings.System.STATUS_BAR_SHOW_BATTERY_PERCENT)
        if (BatteryUtils.getBatteryIntent(requireContext())?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) == false) drop("horizon_battery")
    }

    override fun read() {
        val system = { name: String, usual: Int -> LineageSettings.System.getInt(resolver, name, usual).toString() }
        // What was hidden among the icons has nothing to choose.
        val hidden = Settings.Secure.getString(resolver, "icon_blacklist").orEmpty().split(',')
        of<Preference>("horizon_clock").isVisible = "clock" !in hidden
        of<ChoicePreference>("clock").value = system(LineageSettings.System.STATUS_BAR_CLOCK, 2)
        of<ChoicePreference>("am_pm").apply {
            isVisible = !DateFormat.is24HourFormat(context)
            value = system(LineageSettings.System.STATUS_BAR_AM_PM, 2)
        }
        findPreference<Preference>("horizon_battery")?.isVisible = "battery" !in hidden
        findPreference<ChoicePreference>("battery")?.let {
            it.value = system(LineageSettings.System.STATUS_BAR_BATTERY_STYLE, 0)
            of<ChoicePreference>("percent").value = system(LineageSettings.System.STATUS_BAR_SHOW_BATTERY_PERCENT, 0)
            fitPercent(it.value)
        }
    }

    /** A battery that is a number already says how full it is. */
    private fun fitPercent(style: String?) {
        of<Preference>("percent").isVisible = style != "2"
    }

    private fun keep(key: String, setting: String, then: (String) -> Unit = {}) = choice(key) {
        LineageSettings.System.putInt(resolver, setting, it.toInt())
        then(it)
    }
}

/** What is pulled down or slides in. */
class ControlSettings : PlanetPage(R.xml.planet_control) {
    override fun prepare() {
        choice("opens") { to -> change { it.copy(opens = PhoneChoices.Opens.valueOf(to)) } }
        switch("planet") { on -> change { it.copy(planet = on) } }
        choice("volume") { LineageSettings.Secure.putInt(resolver, LineageSettings.Secure.VOLUME_PANEL_ON_LEFT, it.toInt()) }
        if (!DeviceUtils.hasVolumeKeys(requireContext())) drop("volume")
    }

    override fun read() {
        of<ChoicePreference>("opens").value = choices.opens.name
        of<SwitchPreferenceCompat>("planet").isChecked = choices.planet
        findPreference<ChoicePreference>("volume")?.value = LineageSettings.Secure.getInt(resolver, LineageSettings.Secure.VOLUME_PANEL_ON_LEFT, 0).toString()
    }
}

/** What is pressed and held. */
class GravitySettings : PlanetPage(R.xml.planet_gravity) {
    override fun prepare() {
        switch("power_sky") { on -> change { it.copy(powerSky = on) } }
    }

    override fun read() {
        of<SwitchPreferenceCompat>("power_sky").isChecked = choices.powerSky
    }
}
