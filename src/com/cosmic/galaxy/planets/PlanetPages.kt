/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.planets

import android.app.UiModeManager
import android.content.ContentResolver
import android.content.res.Configuration
import android.hardware.display.AmbientDisplayConfiguration
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings

import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat

import app.cosmic.pages.ChoicePreference
import app.cosmic.world.PhoneChoices
import app.cosmic.world.PhoneTheme

import com.android.settingslib.widget.SliderPreference

import com.cosmic.galaxy.R
import com.cosmic.galaxy.SettingsPreferenceFragment
import com.cosmic.galaxy.utils.DeviceUtils

import lineageos.providers.LineageSettings
import lineageos.trust.TrustInterface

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

/** How the phone looks. */
class AtmosphereSettings : PlanetPage(R.xml.planet_atmosphere) {
    private val modes get() = requireContext().getSystemService(UiModeManager::class.java)!!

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
        choice("night") { modes.setNightModeActivated(it == "night") }
        choice("motion") { PhoneTheme.askLook(resolver, motion = PhoneTheme.Motion.valueOf(it)) }
        choice("letters") { PhoneTheme.askLook(resolver, plain = it == "plain") }
        switch("solid") { PhoneTheme.askLook(resolver, solid = it) }
    }

    override fun read() {
        val theme = PhoneTheme.read(resolver)
        of<SliderPreference>("glass").apply {
            value = Math.round(theme.glass * 20)
            isEnabled = !theme.solid
        }
        val isNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        of<ChoicePreference>("night").value = if (isNight) "night" else "day"
        of<ChoicePreference>("motion").value = theme.motion.name
        of<ChoicePreference>("letters").value = if (theme.plain) "plain" else "theme"
        of<SwitchPreferenceCompat>("solid").isChecked = theme.solid
    }
}

/** The line at the top of every screen. */
class HorizonSettings : PlanetPage(R.xml.planet_horizon) {
    override fun prepare() {
        choice("clock") { LineageSettings.System.putInt(resolver, LineageSettings.System.STATUS_BAR_CLOCK, it.toInt()) }
        choice("battery") { LineageSettings.System.putInt(resolver, LineageSettings.System.STATUS_BAR_BATTERY_STYLE, it.toInt()) }
        switch("drops") { on -> change { it.copy(drops = on) } }
    }

    override fun read() {
        of<ChoicePreference>("clock").value = LineageSettings.System.getInt(resolver, LineageSettings.System.STATUS_BAR_CLOCK, 2).toString()
        of<ChoicePreference>("battery").value = LineageSettings.System.getInt(resolver, LineageSettings.System.STATUS_BAR_BATTERY_STYLE, 0).toString()
        of<SwitchPreferenceCompat>("drops").isChecked = choices.drops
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

/** What is seen before the phone is unlocked. */
class EclipseSettings : PlanetPage(R.xml.planet_eclipse) {
    override fun prepare() {
        val screen = AmbientDisplayConfiguration(requireContext())
        if (!screen.alwaysOnAvailableForUser(UserHandle.myUserId())) drop("always_on")
        else switch("always_on") { Settings.Secure.putInt(resolver, Settings.Secure.DOZE_ALWAYS_ON, if (it) 1 else 0) }
        switch("charging") { on -> change { it.copy(chargingSky = on) } }
    }

    override fun read() {
        findPreference<SwitchPreferenceCompat>("always_on")?.isChecked = AmbientDisplayConfiguration(requireContext()).alwaysOnEnabled(UserHandle.myUserId())
        of<SwitchPreferenceCompat>("charging").isChecked = choices.chargingSky
    }
}

/** What is pressed, held and swiped. */
class GravitySettings : PlanetPage(R.xml.planet_gravity) {
    override fun prepare() {
        switch("power_sky") { on -> change { it.copy(powerSky = on) } }
        if (!DeviceUtils.deviceSupportsFlashLight(requireContext())) drop("torch_long_press_power_gesture")
    }

    override fun read() {
        of<SwitchPreferenceCompat>("power_sky").isChecked = choices.powerSky
    }
}

/** How the phone sounds, feels and glows. */
class PulseSettings : PlanetPage(R.xml.planet_pulse)

/** What keeps the phone safe. */
class ShieldSettings : PlanetPage(R.xml.planet_shield) {
    override fun prepare() {
        if (!TrustInterface.getInstance(requireContext()).hasUsbRestrictor()) drop("shield_usb")
        else choice("usb") { LineageSettings.Global.putInt(resolver, LineageSettings.Global.TRUST_RESTRICT_USB, it.toInt()) }
    }

    override fun read() {
        findPreference<ChoicePreference>("usb")?.value = LineageSettings.Global.getInt(resolver, LineageSettings.Global.TRUST_RESTRICT_USB, 0).toString()
    }
}

/** What changes with place and time. */
class OrbitSettings : PlanetPage(R.xml.planet_orbit)
