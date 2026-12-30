/*
 * SPDX-FileCopyrightText: Cosmic-OS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.cosmic.galaxy

import android.app.Application

import app.cosmic.pages.CosmicPages

import com.cosmic.galaxy.planets.Planets

class GalaxyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CosmicPages.install(this, Planets)
    }
}
