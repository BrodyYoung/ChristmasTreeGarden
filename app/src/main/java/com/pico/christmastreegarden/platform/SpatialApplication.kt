package com.pico.christmastreegarden.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.christmastreegarden.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
