/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.lock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import app.cosmic.lock.ClockPainter
import app.cosmic.lock.LockLook
import app.cosmic.lock.LockLook.Clock
import app.cosmic.lock.Moment
import app.cosmic.lock.placeInPicture

/**
 * Finds the clock a place in front of somebody's own photo. A part of it may be behind what stands in front, which is what
 * makes the picture deep, but the time has to be read.
 */
internal class Spot(context: Context, private val stage: IntSize, private val front: Bitmap?) {
    private val painter = ClockPainter(context)
    private val moment = Moment.of(context, Clock())

    /** [look] with its clock where it can be read, or as it is if it can be already. */
    fun placed(look: LockLook): LockLook {
        if (front == null || !look.depth || stage.width <= 0 || stage.height <= 0) return look
        val clock = look.clock
        if (reads(clock)) return look
        for (share in SIZES) {
            // From where it is upwards, so that as much of it as possible is still behind something.
            var y = clock.y
            while (y >= HIGHEST) {
                val next = clock.copy(size = clock.size * share, y = y)
                if (top(next) > TOP * stage.height && reads(next)) return look.copy(clock = next)
                y -= 0.01f
            }
        }
        // There is something everywhere, so the clock goes in front of it.
        return look.copy(depth = false)
    }

    private fun box(clock: Clock) = painter.bounds(clock, moment, stage.width.toFloat(), stage.height.toFloat())

    private fun top(clock: Clock) = box(clock).top

    private fun reads(clock: Clock): Boolean {
        val whole = box(clock)
        val numerals = box(clock.copy(dateAt = LockLook.Place.NONE, words = ""))
        val date = if (whole.top < numerals.top) RectF(whole.left, whole.top, whole.right, numerals.top) else RectF(whole.left, numerals.bottom, whole.right, whole.bottom)
        // The upper half of a digit says what it is.
        val upper = RectF(numerals.left, numerals.top, numerals.right, numerals.centerY())
        return covered(numerals) <= 0.34f && covered(upper) <= 0.12f && (date.height() < 1 || covered(date) <= 0.08f)
    }

    /** How much of [box] is behind what stands in front, from 0 to 1. */
    private fun covered(box: RectF): Float {
        val picture = front ?: return 0f
        var hidden = 0
        for (row in 0 until ROWS) for (column in 0 until COLUMNS) {
            val at = placeInPicture(
                Offset(box.left + box.width() * (column + 0.5f) / COLUMNS, box.top + box.height() * (row + 0.5f) / ROWS), stage, picture.width, picture.height,
            )
            val x = (at.x * picture.width).toInt()
            val y = (at.y * picture.height).toInt()
            if (x in 0 until picture.width && y in 0 until picture.height && picture.getPixel(x, y) ushr 24 > 100) hidden++
        }
        return hidden / (ROWS * COLUMNS).toFloat()
    }

    private companion object {
        const val COLUMNS = 28
        const val ROWS = 14
        val SIZES = floatArrayOf(1f, 0.85f, 0.72f)

        /** The highest its middle may go, and how much of the screen stays free above it for the status bar. */
        const val HIGHEST = 0.1f
        const val TOP = 0.055f
    }
}
