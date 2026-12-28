package com.example.apexnav

import android.app.Application

/** Starts once per launch: tells the shared app where it lives, then starts it. */
class ApexNavApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidHost.app = this
        DriveService.notificationIcon = R.drawable.ic_shortcut_car
        ApexNav.start()
    }
}
