package br.com.ares.contas.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import br.com.ares.contas.MainActivity
import br.com.ares.contas.R
import br.com.ares.contas.data.local.ContasDao
import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.domain.PaymentStatus
import br.com.ares.contas.domain.paymentSummary
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

data class ReminderSettings(
    val enabled: Boolean = false,
    val threeDaysBefore: Boolean = true,
    val oneDayBefore: Boolean = true,
    val dueDate: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
)

interface ReminderSettingsStore {
    fun settings(): ReminderSettings
    fun save(settings: ReminderSettings)
    fun reconcile(expenses: List<ExpenseEntity>, payments: List<PaymentEntity>)
}

@javax.inject.Singleton
class LocalReminderManager @Inject constructor(@ApplicationContext private val context: Context) : ReminderSettingsStore {
    private val prefs = context.getSharedPreferences("reminder_settings", Context.MODE_PRIVATE)
    override fun settings() = ReminderSettings(
        enabled = prefs.getBoolean("enabled", false),
        threeDaysBefore = prefs.getBoolean("three", true), oneDayBefore = prefs.getBoolean("one", true), dueDate = prefs.getBoolean("due", true),
        hour = prefs.getInt("hour", 9), minute = prefs.getInt("minute", 0),
    )
    override fun save(settings: ReminderSettings) {
        prefs.edit().putBoolean("enabled", settings.enabled).putBoolean("three", settings.threeDaysBefore)
            .putBoolean("one", settings.oneDayBefore).putBoolean("due", settings.dueDate)
            .putInt("hour", settings.hour).putInt("minute", settings.minute).apply()
    }

    override fun reconcile(expenses: List<ExpenseEntity>, payments: List<PaymentEntity>) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val old = prefs.getStringSet("scheduled", emptySet()).orEmpty().toSet()
        old.forEach { key -> pendingIntent(key, false)?.let(alarm::cancel) }
        val config = settings()
        val scheduled = mutableSetOf<String>()
        if (config.enabled) {
            val today = LocalDate.now()
            expenses.forEach { expense ->
                val summary = paymentSummary(expense, payments.filter { it.expenseId == expense.id })
                if (summary.status == PaymentStatus.PAID) return@forEach
                val dueDate = LocalDate.ofEpochDay(expense.dueDateEpochDay)
                listOfNotNull(if (config.threeDaysBefore) 3 else null, if (config.oneDayBefore) 1 else null, if (config.dueDate) 0 else null).forEach reminder@{ before ->
                    val reminderDate = dueDate.minusDays(before.toLong())
                    if (reminderDate < today) return@reminder
                    val key = "${expense.id}:$before"
                    val instant = reminderDate.atTime(config.hour, config.minute).atZone(ZoneId.systemDefault()).toInstant()
                    if (instant.toEpochMilli() <= System.currentTimeMillis()) return@reminder
                    val pending = pendingIntent(key, true, expense.description, dueDate.toString()) ?: return@reminder
                    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant.toEpochMilli(), pending)
                    scheduled += key
                }
            }
        }
        prefs.edit().putStringSet("scheduled", scheduled).apply()
    }

    private fun pendingIntent(key: String, create: Boolean, description: String? = null, dueDate: String? = null): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).setData(Uri.parse("contas://reminder/${Uri.encode(key)}"))
            .putExtra("expense", description).putExtra("due", dueDate).putExtra("id", key.hashCode())
        val flags = if (create) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE else PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, key.hashCode(), intent, flags)
    }

    companion object { const val CHANNEL_ID = "bill_due_reminders" }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(LocalReminderManager.CHANNEL_ID, "Lembretes de vencimento", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val description = intent.getStringExtra("expense").orEmpty()
        val dueDate = intent.getStringExtra("due").orEmpty()
        val title = if (dueDate == LocalDate.now().toString()) "Conta vence hoje" else "Vencimento se aproximando"
        manager.notify(intent.getIntExtra("id", description.hashCode()), NotificationCompat.Builder(context, LocalReminderManager.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText("$description · vencimento $dueDate")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$description vence em $dueDate. Consulte o saldo no aplicativo."))
            .setAutoCancel(true).setContentIntent(open).build())
    }
}

@AndroidEntryPoint
class ReminderRescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var dao: ContasDao
    @Inject lateinit var reminders: LocalReminderManager
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { reminders.reconcile(dao.observeExpenses().first(), dao.observeAllPayments().first()) }
            finally { pending.finish() }
        }
    }
}
