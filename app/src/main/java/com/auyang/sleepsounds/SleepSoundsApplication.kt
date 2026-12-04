package com.auyang.sleepsounds

import android.app.Application
import com.auyang.sleepsounds.data.AppDatabase
import com.auyang.sleepsounds.data.SleepRepository
import com.auyang.sleepsounds.recording.RecorderController

class SleepSoundsApplication : Application() {
    private val database: AppDatabase by lazy { AppDatabase.create(this) }

    val repository: SleepRepository by lazy {
        SleepRepository(this, database.sleepDao())
    }

    val recorderController: RecorderController by lazy {
        RecorderController(this, repository)
    }
}

