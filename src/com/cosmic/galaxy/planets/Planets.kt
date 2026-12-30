/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.planets

import android.app.Activity

import androidx.fragment.app.Fragment

import app.cosmic.core.Globe
import app.cosmic.pages.Dresser
import app.cosmic.pages.GalaxyPlanets
import app.cosmic.pages.Page
import app.cosmic.pages.PageBook
import app.cosmic.pages.Reading

import com.cosmic.galaxy.GalaxySettings
import com.cosmic.galaxy.R

/** The pages of Galaxy, in the order they stand in its ring. */
enum class Planet(val part: String, val page: Class<out Fragment>, val globe: Globe, val title: Int, val line: Int) {
    ATMOSPHERE("atmosphere", AtmosphereSettings::class.java, GalaxyPlanets.ATMOSPHERE, R.string.planet_atmosphere, R.string.planet_atmosphere_line),
    HORIZON("horizon", HorizonSettings::class.java, GalaxyPlanets.HORIZON, R.string.planet_horizon, R.string.planet_horizon_line),
    CONTROL("control", ControlSettings::class.java, GalaxyPlanets.CONTROL, R.string.planet_control, R.string.planet_control_line),
    ECLIPSE("eclipse", EclipseSettings::class.java, GalaxyPlanets.ECLIPSE, R.string.planet_eclipse, R.string.planet_eclipse_line),
    GRAVITY("gravity", GravitySettings::class.java, GalaxyPlanets.GRAVITY, R.string.planet_gravity, R.string.planet_gravity_line),
    PULSE("pulse", PulseSettings::class.java, GalaxyPlanets.PULSE, R.string.planet_pulse, R.string.planet_pulse_line),
    SHIELD("shield", ShieldSettings::class.java, GalaxyPlanets.SHIELD, R.string.planet_shield, R.string.planet_shield_line),
    ORBIT("orbit", OrbitSettings::class.java, GalaxyPlanets.ORBIT, R.string.planet_orbit, R.string.planet_orbit_line),
}

object Planets : PageBook {
    override fun pageOf(activity: Activity, fragment: Fragment): Page? =
        Planet.entries.firstOrNull { it.page == fragment.javaClass }?.let { planet -> Page(planet.globe) { Reading("", null, it.getString(planet.line)) } }

    /** What is reached from the planets, by its folder. */
    private val homes = mapOf(
        "livedisplay" to Planet.ATMOSPHERE, "hardware" to Planet.ORBIT, "statusbar" to Planet.HORIZON, "island" to Planet.HORIZON, "applications" to Planet.ATMOSPHERE, "input" to Planet.GRAVITY, "gestures" to Planet.GRAVITY,
        "sounds" to Planet.PULSE, "notificationlight" to Planet.PULSE, "trust" to Planet.SHIELD, "profiles" to Planet.ORBIT, "health" to Planet.ORBIT, "accessories" to Planet.ORBIT,
    )

    /** What is on a planet is under that planet. */
    override fun planetOf(activity: Activity, fragment: Fragment?): Globe? {
        val name = (fragment ?: activity).javaClass.name
        if (fragment is GalaxySettings || Planet.entries.any { it.page == fragment?.javaClass }) return null
        return homes.entries.firstOrNull { ".${it.key}." in name }?.value?.globe
    }

    /** The ring stands on the sky and dresses itself. */
    override fun dress(activity: Activity, fragment: Fragment?, view: android.view.View, dresser: Dresser): Boolean = fragment is GalaxySettings
}
