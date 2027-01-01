/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy.planets

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.preference.ListPreference
import com.cosmic.galaxy.R
import java.util.concurrent.Executors

/** What stands in the corners of the lock screen. SystemUI knows what there is to choose, and keeps the choice. */
class LockShortcuts(context: Context) {
    private class Shortcut(val id: String, val name: String, val isReady: Boolean, val help: String?)

    private val context = context.applicationContext
    private var shortcuts: List<Shortcut> = emptyList()

    /** Fills [rows], which are those for the start and the end of the screen, and lets them be used once all is known. */
    fun fill(rows: List<ListPreference>) {
        rows.forEachIndexed { at, row ->
            row.setOnPreferenceChangeListener { _, value -> choose(row, SLOTS[at], value as String) }
        }
        reader.execute {
            val found = runCatching {
                ask("affordances") { Shortcut(it.word("id")!!, it.word("name").orEmpty(), it.word("is_enabled") == "1", it.word("enablement_explanation")) }
            }.onFailure { Log.w(TAG, "The shortcuts can't be read", it) }.getOrDefault(emptyList())
            val chosen = runCatching { ask("selections") { it.word("slot_id") to it.word("affordance_id") }.toMap() }.getOrDefault(emptyMap())
            context.mainExecutor.execute {
                shortcuts = found
                rows.forEachIndexed { at, row ->
                    row.entries = (listOf(context.getString(R.string.shortcut_none)) + found.map { it.name }).toTypedArray()
                    row.entryValues = (listOf(NONE) + found.map { it.id }).toTypedArray()
                    row.value = chosen[SLOTS[at]] ?: NONE
                    row.isEnabled = found.isNotEmpty()
                }
            }
        }
    }

    private fun choose(row: ListPreference, slot: String, id: String): Boolean {
        val next = shortcuts.firstOrNull { it.id == id }
        if (next != null && !next.isReady) {
            // Such as the controls of a home with no devices yet.
            Toast.makeText(row.context, next.help ?: context.getString(R.string.shortcut_not_ready, next.name), Toast.LENGTH_LONG).show()
            return false
        }
        reader.execute {
            runCatching {
                val at = BASE.buildUpon().appendPath("selections").build()
                context.contentResolver.delete(at, null, arrayOf(slot))
                if (next != null) context.contentResolver.insert(at, ContentValues().apply {
                    put("slot_id", slot)
                    put("affordance_id", next.id)
                })
            }.onFailure { Log.w(TAG, "The shortcut can't be changed", it) }
        }
        return true
    }

    private fun <T> ask(table: String, read: (Cursor) -> T): List<T> =
        context.contentResolver.query(BASE.buildUpon().appendPath(table).build(), null, null, null, null)?.use { all ->
            buildList { while (all.moveToNext()) add(read(all)) }
        }.orEmpty()

    private fun Cursor.word(column: String): String? = getColumnIndex(column).takeIf { it >= 0 }?.let(::getString)

    private companion object {
        const val TAG = "LockShortcuts"
        const val NONE = ""
        val SLOTS = listOf("bottom_start", "bottom_end")
        val BASE: Uri = Uri.parse("content://com.android.systemui.customization/lockscreen_quickaffordance")
        val reader = Executors.newSingleThreadExecutor { Thread(it, "LockShortcuts") }
    }
}
