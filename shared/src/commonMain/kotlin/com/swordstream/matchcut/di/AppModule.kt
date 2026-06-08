package com.swordstream.matchcut.di

import org.koin.dsl.module

/** Trivial DI-provided value, just to prove Koin resolves (MCG-22). */
class AppInfo(val name: String = "Match Cut")

/** The app's root Koin module. Feature modules are added by later epics. */
val appModule = module {
    single { AppInfo() }
}
