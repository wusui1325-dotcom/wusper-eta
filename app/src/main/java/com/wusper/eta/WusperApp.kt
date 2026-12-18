package com.wusper.eta

import android.app.Application
import android.content.Context
import com.wusper.eta.boot.FastBoot

/**
 * Zero-overhead Application entry point.
 * Starts [FastBoot.kickoff] inside [attachBaseContext] — before any Activity or framework provider —
 * allowing all ContentProviders to be removed from AndroidManifest.xml.
 */
class WusperApp : Application() {
    override fun attachBaseContext(base: Context) {
        FastBoot.kickoff(base)
        super.attachBaseContext(base)
    }
}
