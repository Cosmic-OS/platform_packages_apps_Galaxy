/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.planets

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log

import androidx.fragment.app.Fragment

import app.cosmic.core.Globe
import app.cosmic.pages.Dresser
import app.cosmic.pages.GalaxyPlanets
import app.cosmic.pages.Page
import app.cosmic.pages.PageBook
import app.cosmic.pages.Reading

import com.cosmic.galaxy.GalaxySettings
import com.cosmic.galaxy.R
import lineageos.preference.PartsList

/** What Galaxy has, in the order it stands there. Everything on a planet is Cosmic's own: what Android has is in Settings. */
enum class Planet(val part: String, val page: Class<out Fragment>?, val globe: Globe, val title: Int, val line: Int) {
    ATMOSPHERE("atmosphere", AtmosphereSettings::class.java, GalaxyPlanets.ATMOSPHERE, R.string.planet_atmosphere, R.string.planet_atmosphere_line),
    ORBIT("orbit", null, GalaxyPlanets.ORBIT, R.string.planet_orbit, R.string.planet_orbit_line),
    HORIZON("horizon", HorizonSettings::class.java, GalaxyPlanets.HORIZON, R.string.planet_horizon, R.string.planet_horizon_line),
    CONTROL("control", ControlSettings::class.java, GalaxyPlanets.CONTROL, R.string.planet_control, R.string.planet_control_line),
    GRAVITY("gravity", GravitySettings::class.java, GalaxyPlanets.GRAVITY, R.string.planet_gravity, R.string.planet_gravity_line);

    /** Opens it. The launcher keeps its settings itself, and shows them on pages of its own. */
    fun open(context: Context) {
        val intent = if (page == null) Intent(HOME_SETTINGS).setPackage(LAUNCHER)
        else Intent(PartsList.PARTS_ACTION_PREFIX + "." + part).setComponent(PartsList.LINEAGEPARTS_ACTIVITY)
        runCatching { context.startActivity(intent) }.onFailure { Log.w("Galaxy", "$this can't be opened", it) }
    }

    companion object {
        const val LAUNCHER = "com.android.launcher3"
        const val HOME_SETTINGS = "com.cosmic.launcher.HOME_SETTINGS"
        const val DRAWER_SETTINGS = "com.cosmic.launcher.DRAWER_SETTINGS"

        /** Where the launcher's pages are. */
        const val SETTINGS_ACTIVITY = "app.cosmic.settings.HomeSettings"
    }
}

object Planets : PageBook {
    override fun pageOf(activity: Activity, fragment: Fragment): Page? =
        Planet.entries.firstOrNull { it.page == fragment.javaClass }?.let { planet -> Page(planet.globe) { Reading("", null, it.getString(planet.line)) } }

    /** What is reached from the planets, by its folder. */
    private val homes = mapOf("statusbar" to Planet.HORIZON, "island" to Planet.HORIZON, "input" to Planet.GRAVITY)

    /** What is on a planet is under that planet. */
    override fun planetOf(activity: Activity, fragment: Fragment?): Globe? {
        val name = (fragment ?: activity).javaClass.name
        if (fragment is GalaxySettings || Planet.entries.any { it.page == fragment?.javaClass }) return null
        return homes.entries.firstOrNull { ".${it.key}." in name }?.value?.globe
    }

    /** The ring stands on the sky and dresses itself. */
    override fun dress(activity: Activity, fragment: Fragment?, view: android.view.View, dresser: Dresser): Boolean = fragment is GalaxySettings
}
