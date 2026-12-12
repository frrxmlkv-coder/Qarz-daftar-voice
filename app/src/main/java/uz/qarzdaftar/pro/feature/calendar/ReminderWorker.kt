package uz.qarzdaftar.pro.feature.calendar

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import uz.qarzdaftar.pro.MainActivity
import uz.qarzdaftar.pro.QarzApp
import uz.qarzdaftar.pro.R
import uz.qarzdaftar.pro.core.Money
import uz.qarzdaftar.pro.data.DebtRepository
import uz.qarzdaftar.pro.data.SettingsRepository
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.DebtStatus
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Har kuni ertalab muddati yaqin va o'tgan qarzlar haqida bildirishnoma. */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val debts: DebtRepository,
    private val settings: SettingsRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!settings.current().remindersEnabled) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val ledger = debts.ledger.first()
        val overdue = ledger.debts.filter { it.status == DebtStatus.OVERDUE }
        val soon = ledger.debts.filter { it.status == DebtStatus.DUE_SOON }
        if (overdue.isEmpty() && soon.isEmpty()) return Result.success()

        val lines = buildList {
            overdue.filter { it.debt.direction == DebtDirection.GIVEN }.take(4)
                .forEach { add("⚠ ${it.customerName}: ${Money.format(it.remaining)} (muddati o'tgan)") }
            soon.filter { it.debt.direction == DebtDirection.GIVEN }.take(4)
                .forEach { add("• ${it.customerName}: ${Money.format(it.remaining)} (muddati yaqin)") }
            ledger.debts.filter { it.debt.direction == DebtDirection.TAKEN && (it.status == DebtStatus.OVERDUE || it.status == DebtStatus.DUE_SOON) }
                .take(3).forEach { add("↩ Siz ${it.customerName}ga: ${Money.format(it.remaining)}") }
        }
        val title = "Muddati o'tgan: ${overdue.size}, yaqinlashgan: ${soon.size}"
        val pi = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "calendar")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, QarzApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull().orEmpty())
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } })
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(1001, n) }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            var next = now.toLocalDate().atTime(9, 0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMinutes()
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delay, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily-reminders", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
