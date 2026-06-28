package com.viktoriastoycheva.manicurear

import android.app.Application
import com.viktoriastoycheva.manicurear.network.ApiClient

class App: Application() {
    override fun onCreate() {
        super.onCreate()
        ApiClient.init(this)
    }
}