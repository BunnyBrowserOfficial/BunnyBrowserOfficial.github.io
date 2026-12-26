
package com.bunnybrowser.app

import android.app.Application
import com.google.android.material.color.DynamicColors

class BunnyApp : Application() {

    override fun onCreate() {
        super.onCreate()

        runCatching {
            DynamicColors.applyToActivitiesIfAvailable(this)
        }
    }
}
