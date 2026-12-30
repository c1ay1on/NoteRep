package com.NoteRep.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.NoteRep.NoteRepApp
import com.NoteRep.data.SyncState
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Joins the backend if needed, then uploads every work that is not there yet. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as NoteRepApp).container
        if (container.settings.current().localChildId == null) return Result.success()
        var failed = !container.backend.tryJoinChild()
        if (!failed) {
            for (work in container.dao.unsyncedWorks()) {
                try {
                    val remoteId = container.backend.upload(work)
                    container.dao.setSync(work.workId, SyncState.SYNCED, remoteId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                    container.dao.setSync(work.workId, SyncState.FAILED, null)
                }
            }
        }
        return when {
            !failed -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure() // Tried again on the next app start.
        }
    }

    companion object {
        private const val NAME = "sync"
        private const val MAX_ATTEMPTS = 6

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
