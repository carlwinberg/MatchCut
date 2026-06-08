package com.swordstream.matchcut

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/**
 * iOS entrypoint (MCG-21) — mirror of the Android Activity: a thin
 * UIViewController hosting the shared Compose [App]. iOS is NOT shipped in v1;
 * this exists so the KMP path stays honest (the iosMain compile is the guard).
 */
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
