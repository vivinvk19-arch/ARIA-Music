package com.devxrohan.smusic.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** Retained so pending jobs from older versions terminate safely without uploading. */
class DailyBackupWorker(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result = Result.success()
}
