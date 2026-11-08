package com.example

import android.app.Application
import com.example.data.local.PoolDatabase
import com.example.data.repository.PoolRepository
import com.example.util.NotificationHelper

class PoolApplication : Application() {

    lateinit var database: PoolDatabase
        private set

    lateinit var repository: PoolRepository
        private set

    lateinit var notificationHelper: NotificationHelper
        private set

    override fun onCreate() {
        super.onCreate()
        database = PoolDatabase.getInstance(this)
        repository = PoolRepository(this, database)
        notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannels()
    }
}
