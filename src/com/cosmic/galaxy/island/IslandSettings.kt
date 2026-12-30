/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.island

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle

import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat

import app.cosmic.pages.ChoicePreference
import app.cosmic.world.PhoneChoices
import app.cosmic.world.PhoneChoices.Fill
import app.cosmic.world.PhoneChoices.Island
import app.cosmic.world.PhoneChoices.News
import app.cosmic.world.PhoneChoices.Tap
import app.cosmic.world.PhoneChoices.Wish

import com.android.settingslib.utils.ThreadUtils

import com.cosmic.galaxy.R
import com.cosmic.galaxy.planets.PlanetPage

/** The pill round the camera that tells what is going on. */
class IslandSettings : PlanetPage(R.xml.island_settings) {
    private val news = mapOf(
        "live" to News.LIVE, "apps" to News.APPS, "music" to News.MUSIC, "notes" to News.NOTES,
        "charging" to News.CHARGING, "sound" to News.SOUND, "bluetooth" to News.BLUETOOTH,
    )

    override fun prepare() {
        switch("island") { on ->
            change { it.copy(drops = on) }
            show(on)
        }
        news.forEach { (key, what) -> switch(key) { on -> changeIsland { it.copy(without = if (on) it.without - what else it.without + what) } } }
        choice("fill") { to -> changeIsland { it.copy(fill = Fill.valueOf(to)) } }
        switch("light") { on -> changeIsland { it.copy(light = on) } }
        switch("turns") { on -> changeIsland { it.copy(turns = on) } }
        choice("tap") { to -> changeIsland { it.copy(tap = Tap.valueOf(to)) } }
        choice("stays") { to -> changeIsland { it.copy(stays = to.toInt()) } }
    }

    override fun read() {
        val island = choices.island
        of<SwitchPreferenceCompat>("island").isChecked = choices.drops
        news.forEach { (key, what) -> of<SwitchPreferenceCompat>(key).isChecked = island.tells(what) }
        of<ChoicePreference>("fill").value = island.fill.name
        of<SwitchPreferenceCompat>("light").isChecked = island.light
        of<SwitchPreferenceCompat>("turns").isChecked = island.turns
        of<ChoicePreference>("tap").value = island.tap.name
        of<ChoicePreference>("stays").value = island.stays.toString()
        show(choices.drops)
    }

    /** Without an island there is nothing to choose about it. */
    private fun show(isOn: Boolean) = listOf("tells", "look", "touch").forEach { of<PreferenceCategory>(it).isVisible = isOn }

    private fun changeIsland(how: (Island) -> Island) = change { it.copy(island = how(it.island)) }
}

/** What each app may tell in the island. */
class IslandAppsSettings : PlanetPage(R.xml.island_apps) {
    private class App(val name: String, val label: CharSequence, val icon: Drawable)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val apps = requireContext().packageManager
        ThreadUtils.postOnBackgroundThread {
            val found = apps.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.ResolveInfoFlags.of(0))
                .distinctBy { it.activityInfo.packageName }
                .map { App(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(apps), it.activityInfo.applicationInfo.loadIcon(apps)) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label.toString() })
            ThreadUtils.postOnMainThread { if (isAdded) fill(found) }
        }
    }

    /** Apps that differ from the rest come first. */
    private fun fill(apps: List<App>) {
        val island = choices.island
        val (special, others) = apps.partition { island.wish(it.name) != Wish.BUSY || it.name in PhoneChoices.LIVE_APPS }
        mapOf("special" to special, "others" to others).forEach { (key, part) ->
            val group = of<PreferenceCategory>(key)
            group.removeAll()
            part.forEach { group.addPreference(row(it, island)) }
            group.isVisible = part.isNotEmpty()
        }
    }

    private fun row(app: App, island: Island): Preference = ListPreference(requireContext()).apply {
        key = app.name
        isPersistent = false
        title = app.label
        dialogTitle = app.label
        icon = app.icon
        setEntries(R.array.island_wish_names)
        setEntryValues(R.array.island_wish_values)
        value = island.wish(app.name).name
        summary = entry
        setOnPreferenceChangeListener { row, value ->
            val wish = Wish.valueOf(value as String)
            change { it.copy(island = it.island.with(app.name, wish)) }
            row.summary = resources.getStringArray(R.array.island_wish_names)[wish.ordinal]
            true
        }
    }
}
