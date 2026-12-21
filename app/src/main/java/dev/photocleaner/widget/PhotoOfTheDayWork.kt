// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** The daily draw: asks for the day's photo (which only changes on a new day) and redraws every widget. */
class PhotoOfTheDayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PhotoOfTheDayWidget().updateAll(applicationContext)
        return Result.success()
    }
}

object PhotoOfTheDayWork {
    private const val NAME = "photo-of-the-day"

    /** Every 24 hours while a widget exists; keeps the existing schedule when there already is one. */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<PhotoOfTheDayWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
