package com.gonatice.widgetplanner

import android.app.Application
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.WeatherRepository

class WidgetPlannerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlannerRepository.get(this)
        WeatherRepository.init(this)
        // Weather works without permission too (approximate location from the network).
        WeatherRepository.schedule(this)
    }
}
