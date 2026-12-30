/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.Fragment

import app.cosmic.glass.GlassKind
import app.cosmic.pages.CosmicPages
import app.cosmic.pages.PageLook
import app.cosmic.pages.PlanetRing

import com.cosmic.galaxy.planets.Planet

import lineageos.preference.PartsList

/** Galaxy itself: every page is a planet in a ring. The one in front says what is on it. */
class GalaxySettings : Fragment() {
    private var front = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val context = requireContext()
        front = state?.getInt(FRONT) ?: front
        val density = resources.displayMetrics.density
        fun dp(size: Int) = (size * density).toInt()
        val name = TextView(context)
        val line = TextView(context)
        val open = Button(context, null, 0)
        val ring = PlanetRing(context, Planet.entries.map { it.globe }, Planet.entries.map { getString(it.title) + ". " + getString(it.line) })
        fun say(index: Int) {
            front = index
            name.setText(Planet.entries[index].title)
            line.setText(Planet.entries[index].line)
        }
        ring.onFront = ::say
        ring.onOpen = ::open
        ring.show(front)
        say(front)
        name.gravity = Gravity.CENTER
        name.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        line.gravity = Gravity.CENTER
        line.textSize = 16f
        open.setText(R.string.galaxy_open)
        open.isAllCaps = false
        open.textSize = 16f
        open.gravity = Gravity.CENTER
        open.setPadding(dp(34), 0, dp(34), 0)
        open.setOnClickListener { open(front) }

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        column.addView(ring, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(name, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        column.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(24), dp(6), dp(24), dp(20)) })
        column.addView(open, LinearLayout.LayoutParams(WRAP_CONTENT, dp(52)).apply { bottomMargin = dp(40) })
        val page = ScrollView(context)
        page.isFillViewport = true
        page.isVerticalScrollBarEnabled = false
        page.addView(column, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        CosmicPages.of(requireActivity())?.run {
            wear(page) {
                val ink = theme.ink.toArgb()
                name.typeface = PageLook.typeface(context, theme)
                name.textSize = PageLook.fit(theme, 42f)
                name.setTextColor(ink)
                line.typeface = PageLook.body(context)
                line.setTextColor(theme.muted.toArgb())
                open.typeface = PageLook.body(context)
                open.setTextColor(PageLook.cardInk(context))
                ring.pace = theme.motion.pace
                ring.invalidate()
            }
            glass(open, 26f, GlassKind.CHIP)
        }
        return page
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        state.putInt(FRONT, front)
    }

    private fun open(index: Int) = startActivity(partOf(Planet.entries[index].part))

    companion object {
        private const val FRONT = "front"

        /** The page of Galaxy called [part]. */
        fun partOf(part: String): Intent =
            Intent(PartsList.PARTS_ACTION_PREFIX + "." + part).setComponent(PartsList.LINEAGEPARTS_ACTIVITY)
    }
}
