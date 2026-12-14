package com.ahmed.netquota

import android.app.Application
import com.google.firebase.FirebaseApp

class NetQuotaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            FirebaseApp.initializeApp(this)
        } catch (_: Exception) {
        }
    }
}
