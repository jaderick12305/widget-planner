package com.gonatice.widgetplanner

import android.app.Application
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.WeatherRepository

class WidgetPlannerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlannerRepository.get(this)
        WeatherRepository.init(this)
        val s = WeatherRepository.settings(this)
        if (s.city != null || (s.useDeviceLocation && WeatherRepository.hasLocationPermission(this))) {
            WeatherRepository.schedule(this)
        }
    }
}
