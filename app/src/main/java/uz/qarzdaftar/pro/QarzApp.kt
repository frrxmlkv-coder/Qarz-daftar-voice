package uz.qarzdaftar.pro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uz.qarzdaftar.pro.data.SmsRepository
import uz.qarzdaftar.pro.feature.calendar.ReminderWorker
import javax.inject.Inject

@HiltAndroidApp
class QarzApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var sms: SmsRepository

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        uz.qarzdaftar.pro.design.Lang.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, uz.qarzdaftar.pro.design.tr("Qarz eslatmalari"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = uz.qarzdaftar.pro.design.tr("To'lov muddati yaqinlashgan va o'tgan qarzlar")
            }
        )
        appScope.launch { runCatching { sms.ensureDefaults() } }
        ReminderWorker.schedule(this)
    }

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
    }
}
