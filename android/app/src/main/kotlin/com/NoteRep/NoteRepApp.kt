package com.NoteRep

import android.app.Application
import com.NoteRep.di.AppContainer
import com.NoteRep.sync.SyncWorker

class NoteRepApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SyncWorker.enqueue(this)
    }
}
