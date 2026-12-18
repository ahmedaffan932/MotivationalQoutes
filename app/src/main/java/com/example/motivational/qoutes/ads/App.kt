package com.example.motivational.qoutes.ads

import android.app.Application
import com.google.firebase.FirebaseApp
import dagger.hilt.android.HiltAndroidApp
import com.example.motivational.qoutes.fcm.services.FcmFireBaseID

@HiltAndroidApp
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        FcmFireBaseID.subscribeToTopic()
        FirebaseApp.initializeApp(this)
        // The quote import is NOT started here: this runs in every process, also in the reminder's own
        // (":remote") and in starts without a screen. Android may pause such a process in the middle of
        // the import while it holds the database's write lock. The screens start it (QuoteImport.start).
    }

}
