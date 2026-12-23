package com.smouldering_durtles.wk.domain

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import javax.inject.Inject

/**
 * Phase 0 smoke check: proves `:core` (pure Kotlin/JVM, no Android SDK) builds, is
 * constructor-`@Inject`-able (`javax.inject`, no Hilt/Dagger processor in `:core`), and that
 * `:app`'s Hilt graph can resolve it. Moves no logic. Safe
 * to delete once real domain classes land in `:core`.
 */
class CoreSmoke @Inject constructor() {
    val status: String = "core is wired up"

    fun wiredAt(): Instant = Clock.System.now()
}
