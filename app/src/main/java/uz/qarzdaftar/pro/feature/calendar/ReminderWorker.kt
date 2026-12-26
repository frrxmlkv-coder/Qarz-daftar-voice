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
    private val sms: uz.qarzdaftar.pro.data.SmsRepository,
    private val commerce: uz.qarzdaftar.pro.data.CommerceRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val sentSms = runCatching { autoSms() }.getOrDefault(0)
        if (!settings.current().remindersEnabled) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        runCatching { lowStockNotice() }
        val ledger = debts.ledger.first()
        val overdue = ledger.debts.filter { it.status == DebtStatus.OVERDUE }
        val soon = ledger.debts.filter { it.status == DebtStatus.DUE_SOON }
        if (overdue.isEmpty() && soon.isEmpty() && sentSms == 0) return Result.success()

        val lines = buildList {
            overdue.filter { it.debt.direction == DebtDirection.GIVEN }.take(4)
                .forEach { add("⚠ ${it.customerName}: ${Money.format(it.remaining)} (muddati o'tgan)") }
            soon.filter { it.debt.direction == DebtDirection.GIVEN }.take(4)
                .forEach { add("• ${it.customerName}: ${Money.format(it.remaining)} (muddati yaqin)") }
            ledger.debts.filter { it.debt.direction == DebtDirection.TAKEN && (it.status == DebtStatus.OVERDUE || it.status == DebtStatus.DUE_SOON) }
                .take(3).forEach { add("↩ Siz ${it.customerName}ga: ${Money.format(it.remaining)}") }
        }
        val title = "Muddati o'tgan: ${overdue.size}, yaqinlashgan: ${soon.size}" + if (sentSms > 0) " · $sentSms ta SMS yuborildi" else ""
        val pi = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "calendar")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, QarzApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(uz.qarzdaftar.pro.design.tr(title))
            .setContentText(uz.qarzdaftar.pro.design.tr(lines.firstOrNull().orEmpty()))
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(uz.qarzdaftar.pro.design.tr(it)) } })
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(1001, n) }
        return Result.success()
    }

    /** Kam qolgan yoki tugagan tovarlar haqida alohida eslatma (mahsulot bo'lsa). */
    private suspend fun lowStockNotice() {
        val low = commerce.products.first().filter { !it.product.archived && (it.lowStock || it.product.stockMilli <= 0) }
            .sortedBy { it.product.stockMilli }
        if (low.isEmpty()) return
        val lines = low.take(6).map { r ->
            "📦 ${r.product.name}: " + if (r.product.stockMilli <= 0) uz.qarzdaftar.pro.design.tr("tugagan")
            else uz.qarzdaftar.pro.domain.SaleMath.formatQty(r.product.stockMilli, r.product.unit)
        }
        val pi = PendingIntent.getActivity(
            applicationContext, 1,
            Intent(applicationContext, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "inventory")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, QarzApp.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(uz.qarzdaftar.pro.design.tr("Kam qolgan tovarlar: {}").replace("{}", low.size.toString()))
            .setContentText(lines.first())
            .setStyle(NotificationCompat.InboxStyle().also { st -> lines.forEach { st.addLine(it) } })
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(1002, n) }
    }

    /**
     * Har kuni ertalab: muddati o'tgan qarzdorlarga (3 kunda bir martadan ko'p emas) va
     * ertaga to'lashi kerak bo'lganlarga avtomatik SMS. Kuniga ko'pi bilan [DAILY_LIMIT] ta.
     */
    private suspend fun autoSms(): Int {
        val s = settings.current()
        if (!s.smsDailyReminders || !sms.canAutoSend()) return 0
        val ledger = debts.ledger.first()
        var sent = 0
        for (c in ledger.customers) {
            if (sent >= DAILY_LIMIT) break
            val cust = c.customer
            if (cust.phone.isBlank() || !cust.smsEnabled || cust.archived || c.receivable <= 0) continue
            val open = ledger.debts.filter { it.debt.customerId == cust.id && it.debt.direction == DebtDirection.GIVEN && it.isOpen }
            val overdueDue = open.filter { it.status == DebtStatus.OVERDUE }.mapNotNull { it.nextDue }.minOrNull()
            val tomorrowDue = open.mapNotNull { it.nextDue }.firstOrNull { uz.qarzdaftar.pro.core.Dates.daysFromToday(it) == 1L }
            val (type, due, window) = when {
                overdueDue != null -> Triple(uz.qarzdaftar.pro.domain.model.SmsType.OVERDUE, overdueDue, 3 * DAY)
                tomorrowDue != null -> Triple(uz.qarzdaftar.pro.domain.model.SmsType.DUE_SOON, tomorrowDue, 2 * DAY)
                else -> continue
            }
            if (sms.sentWithin(cust.id, type, window)) continue
            val draft = sms.prepare(type, cust.id, null, cust.phone, cust.name, c.receivable, c.receivable, due, s.shopName)
            if (sms.sendDirect(draft, draft.body).isSuccess) sent++
        }
        return sent
    }

    companion object {
        private const val DAILY_LIMIT = 25
        private const val DAY = 24 * 3600_000L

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
