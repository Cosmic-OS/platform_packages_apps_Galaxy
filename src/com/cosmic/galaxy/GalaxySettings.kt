/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import app.cosmic.pages.CosmicPages
import app.cosmic.pages.PageLook
import app.cosmic.pages.PlanetRing
import com.cosmic.galaxy.planets.Planet
import com.cosmic.galaxy.search.BaseSearchIndexProvider
import com.cosmic.galaxy.search.SearchIndexableRaw
import com.cosmic.galaxy.search.Searchable

/** Galaxy itself: a ring of planets to turn, and below it the same as a list that says what each of them is for. */
class GalaxySettings : Fragment(), Searchable {
    private var front = 0

    /** One line of the list. */
    private class Line(context: Context, planet: Planet) : LinearLayout(context) {
        val name = TextView(context)
        val note = TextView(context)

        init {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            name.setText(planet.title)
            name.textSize = 19f
            note.setText(planet.line)
            note.textSize = 14.5f
            addView(name)
            addView(note)
            isFocusable = true
            val press = TypedValue()
            if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, press, true)) foreground = context.getDrawable(press.resourceId)
            contentDescription = context.getString(planet.title) + ". " + context.getString(planet.line)
            setOnClickListener { planet.open(context) }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val context = requireContext()
        front = (state?.getInt(FRONT) ?: front).coerceIn(Planet.entries.indices)
        val density = resources.displayMetrics.density
        fun dp(size: Int) = (size * density).toInt()
        val ring = PlanetRing(context, Planet.entries.map { it.globe }, Planet.entries.map { getString(it.title) + ". " + getString(it.line) })
        val lines = Planet.entries.map { Line(context, it) }
        val list = LinearLayout(context)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, dp(8), 0, dp(8))
        lines.forEach {
            it.setPadding(dp(24), dp(11), dp(24), dp(11))
            list.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        // What stands in front of the ring is lit in the list too.
        fun light() {
            val ink = PageLook.cardInk(context)
            val accent = CosmicPages.of(requireActivity())?.theme?.accent?.toArgb() ?: ink
            // The accent has to be readable on the card.
            val lit = if (PageLook.isNight(context) || ColorUtils.calculateLuminance(accent) < 0.3) accent else ink
            lines.forEachIndexed { i, line ->
                line.name.setTextColor(if (i == front) lit else ink)
                line.note.setTextColor(ColorUtils.setAlphaComponent(ink, 0xB3))
            }
        }
        ring.onFront = {
            front = it
            light()
        }
        ring.onOpen = { Planet.entries[it].open(context) }
        ring.show(front)

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.addView(ring, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(16), dp(4), dp(16), dp(40)) })
        val page = ScrollView(context)
        page.isFillViewport = true
        page.isVerticalScrollBarEnabled = false
        page.addView(column, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        CosmicPages.of(requireActivity())?.run {
            wear(page) {
                lines.forEach {
                    it.name.typeface = PageLook.body(context)
                    it.note.typeface = PageLook.body(context)
                }
                light()
                ring.pace = theme.motion.pace
                ring.invalidate()
            }
            glass(list)
        }
        return page
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt(FRONT, front)
    }

    companion object {
        private const val FRONT = "front"

        /** The launcher's own pages, which the search of Settings doesn't know about otherwise. */
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: Searchable.SearchIndexProvider = object : BaseSearchIndexProvider() {
            override fun getRawDataToIndex(context: Context): List<SearchIndexableRaw> {
                fun page(id: String, name: Int, words: Int, action: String) = SearchIndexableRaw(context).apply {
                    key = id
                    title = context.getString(name)
                    keywords = context.getString(words)
                    screenTitle = context.getString(R.string.planet_orbit)
                    intentAction = action
                    intentTargetPackage = Planet.LAUNCHER
                    intentTargetClass = Planet.SETTINGS_ACTIVITY
                }
                return listOf(
                    page("orbit_home", R.string.orbit_home, R.string.orbit_home_words, Planet.HOME_SETTINGS),
                    page("orbit_drawer", R.string.orbit_drawer, R.string.orbit_drawer_words, Planet.DRAWER_SETTINGS),
                )
            }
        }
    }
}
