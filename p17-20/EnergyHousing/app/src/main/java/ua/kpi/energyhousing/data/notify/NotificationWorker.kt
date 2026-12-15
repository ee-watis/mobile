package ua.kpi.energyhousing.data.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ua.kpi.energyhousing.EcoDimApplication
import ua.kpi.energyhousing.core.notify.NotificationCategory
import ua.kpi.energyhousing.core.notify.PlannedNotification
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Фонове завдання WorkManager, яке показує заплановане сповіщення (ПР18, середній рівень).
 * WorkManager гарантує виконання навіть після закриття застосунку чи перезавантаження,
 * тому підходить для нагадувань «через N хвилин» або «щодня о 9:00».
 */
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val category = inputData.getString(KEY_CATEGORY)?.let { NotificationCategory.valueOf(it) } ?: return Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: return Result.failure()
        val text = inputData.getString(KEY_TEXT).orEmpty()
        val container = (applicationContext as EcoDimApplication).container
        // Перевірка категорії відбувається в момент показу: якщо користувач вимкнув її,
        // поки сповіщення чекало в черзі, воно не з'явиться.
        container.notifier.show(category, title, text, note = "WorkManager")
        return Result.success()
    }

    companion object {
        const val KEY_CATEGORY = "category"
        const val KEY_TITLE = "title"
        const val KEY_TEXT = "text"
        const val TAG = "eco-planned"

        /** Ставить сповіщення в чергу WorkManager із затримкою. */
        fun schedule(context: Context, p: PlannedNotification): UUID {
            val request = OneTimeWorkRequestBuilder<NotificationWorker>()
                .setInitialDelay(p.delaySec, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_CATEGORY to p.category.name, KEY_TITLE to p.title, KEY_TEXT to p.text))
                .addTag(TAG)
                .addTag("cat:${p.category.name}")
                .build()
            WorkManager.getInstance(context).enqueue(request)
            return request.id
        }

        fun cancelAll(context: Context) = WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }
}
