package br.com.ares.contas.data

import androidx.room.withTransaction
import br.com.ares.contas.data.local.*
import br.com.ares.contas.domain.Money
import br.com.ares.contas.domain.paymentSummary
import br.com.ares.contas.notifications.ReminderSettings
import br.com.ares.contas.notifications.ReminderSettingsStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

@Singleton
class BackupRepository @Inject constructor(
    private val database: ContasDatabase,
    private val dao: ContasDao,
    private val reminderSettingsStore: ReminderSettingsStore,
    private val initialScreenSettingsStore: InitialScreenSettingsStore,
) {
    suspend fun exportJson(): String {
        val data = database.withTransaction {
            BackupData(dao.getAllCategories(), dao.getAllRecurrences(), dao.getAllExpenses(), dao.getAllRecurrenceExceptions(), dao.getAllPayments())
        }
        val json = encode(data, reminderSettingsStore.settings(), initialScreenSettingsStore.initialScreen()).toString(2)
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) { "O backup exportado excede o limite de 20 MB." }
        return json
    }

    suspend fun restoreJson(json: String) {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) { "O arquivo de backup excede o limite de 20 MB." }
        val (data, reminderSettings, initialScreen) = decode(json)
        validate(data, reminderSettings)
        database.withTransaction {
            dao.clearPayments()
            dao.clearRecurrenceExceptions()
            dao.clearExpenses()
            dao.clearRecurrences()
            dao.clearCategories()
            dao.insertCategories(data.categories)
            dao.insertRecurrences(data.recurrences)
            dao.insertExpenses(data.expenses)
            dao.insertRecurrenceExceptions(data.exceptions)
            dao.insertPayments(data.payments)
        }
        reminderSettingsStore.save(reminderSettings)
        reminderSettingsStore.reconcile(data.expenses, data.payments)
        initialScreenSettingsStore.saveInitialScreen(initialScreen)
    }

    suspend fun exportCsv(): String {
        val data = database.withTransaction { BackupData(dao.getAllCategories(), emptyList(), dao.getAllExpenses(), emptyList(), dao.getAllPayments()) }
        val categoryNames = data.categories.associate { it.id to it.name }
        val paymentsByExpense = data.payments.groupBy { it.expenseId }
        val formatter = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale("pt", "BR"))
        val output = StringBuilder("Descrição;Categoria;Vencimento;Valor devido;Total pago;Saldo pendente;Status;Data do pagamento;Valor do pagamento\r\n")
        data.expenses.sortedBy { it.dueDateEpochDay }.forEach { expense ->
            val payments = paymentsByExpense[expense.id].orEmpty().sortedBy { it.paidAtEpochDay }
            val summary = paymentSummary(expense, payments)
            val status = when {
                summary.status.name == "PAID" -> "Paga"
                summary.status.name == "PARTIAL" && summary.overdue -> "Parcialmente paga · vencida"
                summary.status.name == "PARTIAL" -> "Parcialmente paga"
                summary.overdue -> "Vencida"
                else -> "Pendente"
            }
            val base = listOf(
                csv(expense.description), csv(categoryNames[expense.categoryId].orEmpty()),
                csv(LocalDate.ofEpochDay(expense.dueDateEpochDay).format(formatter)),
                Money.formatCents(expense.amountCents), Money.formatCents(summary.totalPaidCents), Money.formatCents(summary.balanceCents), csv(status),
            )
            if (payments.isEmpty()) output.append(base.joinToString(";")).append(";;\r\n")
            else payments.forEach { payment ->
                output.append(base.joinToString(";")).append(';')
                    .append(csv(LocalDate.ofEpochDay(payment.paidAtEpochDay).format(formatter))).append(';')
                    .append(Money.formatCents(payment.amountCents)).append("\r\n")
            }
        }
        return "\uFEFF$output"
    }

    private fun encode(data: BackupData, settings: ReminderSettings, initialScreen: InitialScreen): JSONObject = JSONObject().apply {
        put("format", "contas-a-pagar-backup")
        put("formatVersion", FORMAT_VERSION)
        put("exportedAtEpochMillis", System.currentTimeMillis())
        put("categories", JSONArray().also { array -> data.categories.forEach { row -> array.put(JSONObject().apply {
            put("id", row.id); put("name", row.name); put("colorHex", row.colorHex); put("archived", row.archived); put("createdAtEpochMillis", row.createdAtEpochMillis)
        }) } })
        put("recurrences", JSONArray().also { array -> data.recurrences.forEach { row -> array.put(JSONObject().apply {
            put("id", row.id); put("frequency", row.frequency); put("interval", row.interval); put("anchorDateEpochDay", row.anchorDateEpochDay); put("createdAtEpochMillis", row.createdAtEpochMillis)
            put("description", row.description); put("amountCents", row.amountCents); put("categoryId", row.categoryId); put("notes", row.notes.jsonValue()); put("endDateEpochDay", row.endDateEpochDay.jsonValue())
            put("amountMode", row.amountMode); put("installmentCount", row.installmentCount.jsonValue()); put("futureOccurrenceCount", row.futureOccurrenceCount.jsonValue())
        }) } })
        put("expenses", JSONArray().also { array -> data.expenses.forEach { row -> array.put(JSONObject().apply {
            put("id", row.id); put("description", row.description); put("amountCents", row.amountCents); put("dueDateEpochDay", row.dueDateEpochDay); put("categoryId", row.categoryId)
            put("recurrenceId", row.recurrenceId.jsonValue()); put("occurrenceDateEpochDay", row.occurrenceDateEpochDay.jsonValue()); put("notes", row.notes.jsonValue()); put("createdAtEpochMillis", row.createdAtEpochMillis); put("occurrenceEdited", row.occurrenceEdited)
        }) } })
        put("recurrenceExceptions", JSONArray().also { array -> data.exceptions.forEach { row -> array.put(JSONObject().apply {
            put("recurrenceId", row.recurrenceId); put("occurrenceDateEpochDay", row.occurrenceDateEpochDay); put("reason", row.reason); put("createdAtEpochMillis", row.createdAtEpochMillis)
        }) } })
        put("payments", JSONArray().also { array -> data.payments.forEach { row -> array.put(JSONObject().apply {
            put("id", row.id); put("expenseId", row.expenseId); put("amountCents", row.amountCents); put("paidAtEpochDay", row.paidAtEpochDay); put("createdAtEpochMillis", row.createdAtEpochMillis)
        }) } })
        put("reminderSettings", JSONObject().apply {
            put("enabled", settings.enabled); put("threeDaysBefore", settings.threeDaysBefore); put("oneDayBefore", settings.oneDayBefore); put("dueDate", settings.dueDate); put("hour", settings.hour); put("minute", settings.minute)
        })
        put("appSettings", JSONObject().apply { put("initialScreen", initialScreen.route) })
    }

    private fun decode(raw: String): Triple<BackupData, ReminderSettings, InitialScreen> = try {
        val root = JSONObject(raw)
        require(root.getString("format") == "contas-a-pagar-backup") { "O arquivo não é um backup do Contas a Pagar." }
        require(root.requiredLong("formatVersion") == FORMAT_VERSION.toLong()) { "Versão de backup não suportada." }
        val categories = root.getJSONArray("categories").mapObjects { CategoryEntity(it.requiredString("id"), it.requiredString("name"), it.requiredString("colorHex"), it.requiredBoolean("archived"), it.requiredLong("createdAtEpochMillis")) }
        val recurrences = root.getJSONArray("recurrences").mapObjects { RecurrenceEntity(
            it.requiredString("id"), it.requiredString("frequency"), if (it.has("futureOccurrenceCount")) it.requiredInt("interval") else 1, it.requiredLong("anchorDateEpochDay"), it.requiredLong("createdAtEpochMillis"),
            it.requiredString("description"), it.requiredLong("amountCents"), it.requiredString("categoryId"), it.nullableString("notes"), it.nullableLong("endDateEpochDay"),
            it.optString("amountMode", "REPEAT_AMOUNT"), if (it.has("installmentCount") && !it.isNull("installmentCount")) it.getInt("installmentCount") else null,
            if (it.has("futureOccurrenceCount") && !it.isNull("futureOccurrenceCount")) it.getInt("futureOccurrenceCount") else null,
        ) }
        val expenses = root.getJSONArray("expenses").mapObjects { ExpenseEntity(
            it.requiredString("id"), it.requiredString("description"), it.requiredLong("amountCents"), it.requiredLong("dueDateEpochDay"), it.requiredString("categoryId"),
            it.nullableString("recurrenceId"), it.nullableLong("occurrenceDateEpochDay"), it.nullableString("notes"), it.requiredLong("createdAtEpochMillis"), it.requiredBoolean("occurrenceEdited"),
        ) }
        val exceptions = root.getJSONArray("recurrenceExceptions").mapObjects { RecurrenceExceptionEntity(it.requiredString("recurrenceId"), it.requiredLong("occurrenceDateEpochDay"), it.requiredString("reason"), it.requiredLong("createdAtEpochMillis")) }
        val payments = root.getJSONArray("payments").mapObjects { PaymentEntity(it.requiredString("id"), it.requiredString("expenseId"), it.requiredLong("amountCents"), it.requiredLong("paidAtEpochDay"), it.requiredLong("createdAtEpochMillis")) }
        val settings = root.getJSONObject("reminderSettings").let { ReminderSettings(it.requiredBoolean("enabled"), it.requiredBoolean("threeDaysBefore"), it.requiredBoolean("oneDayBefore"), it.requiredBoolean("dueDate"), it.requiredInt("hour"), it.requiredInt("minute")) }
        val initialScreen = if (root.has("appSettings")) root.getJSONObject("appSettings").let { appSettings ->
            val route = appSettings.requiredString("initialScreen")
            InitialScreen.entries.firstOrNull { it.route == route }
                ?: throw IllegalArgumentException("Tela inicial inválida no backup.")
        } else InitialScreen.BILLS
        Triple(BackupData(categories, recurrences, expenses, exceptions, payments), settings, initialScreen)
    } catch (e: JSONException) {
        throw IllegalArgumentException("Arquivo de backup inválido ou incompleto.", e)
    }

    private fun validate(data: BackupData, settings: ReminderSettings) {
        require(settings.hour in 0..23 && settings.minute in 0..59) { "Configuração de horário inválida." }
        val categoryIds = data.categories.map { it.id }
        require(categoryIds.none(String::isBlank) && categoryIds.distinct().size == categoryIds.size) { "Categorias com identificadores inválidos ou repetidos." }
        require(data.categories.all { it.name.isNotBlank() && it.name.length <= 80 }) { "Nome de categoria inválido." }
        require(data.categories.map { it.name.trim().lowercase(Locale.ROOT) }.distinct().size == data.categories.size) { "O backup contém categorias repetidas." }
        val categorySet = categoryIds.toSet()
        val recurrenceIds = data.recurrences.map { it.id }
        require(recurrenceIds.none(String::isBlank) && recurrenceIds.distinct().size == recurrenceIds.size) { "Regras recorrentes com identificadores inválidos ou repetidos." }
        val recurrenceSet = recurrenceIds.toSet()
        data.recurrences.forEach { rule ->
            require(rule.frequency in setOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY") && rule.interval > 0) { "Regra recorrente inválida." }
            require(rule.amountCents > 0 && rule.description.isNotBlank() && rule.categoryId in categorySet) { "Dados da regra recorrente inválidos." }
            require(rule.amountMode in setOf("REPEAT_AMOUNT", "INSTALLMENTS") && (rule.amountMode != "INSTALLMENTS" || (rule.installmentCount ?: 0) > 0)) { "Configuração de parcelas inválida." }
            require(rule.futureOccurrenceCount == null || (rule.amountMode == "REPEAT_AMOUNT" && rule.futureOccurrenceCount > 0)) { "Quantidade de ocorrências futuras inválida." }
            requireValidDay(rule.anchorDateEpochDay)
            rule.endDateEpochDay?.let { end -> requireValidDay(end); require(end >= rule.anchorDateEpochDay) { "Fim da regra anterior ao início." } }
        }
        val expenseIds = data.expenses.map { it.id }
        require(expenseIds.none(String::isBlank) && expenseIds.distinct().size == expenseIds.size) { "Despesas com identificadores inválidos ou repetidos." }
        val expenseSet = expenseIds.toSet()
        val expenseById = data.expenses.associateBy { it.id }
        data.expenses.forEach { expense ->
            require(expense.description.isNotBlank() && expense.amountCents > 0 && expense.categoryId in categorySet) { "Despesa inválida ou sem categoria." }
            requireValidDay(expense.dueDateEpochDay)
            require((expense.recurrenceId == null && expense.occurrenceDateEpochDay == null) || (expense.recurrenceId != null && expense.recurrenceId in recurrenceSet && expense.occurrenceDateEpochDay != null)) { "Vínculo de ocorrência inválido." }
            expense.occurrenceDateEpochDay?.let(::requireValidDay)
        }
        val occurrenceKeys = data.expenses.filter { it.recurrenceId != null }.map { "${it.recurrenceId}:${it.occurrenceDateEpochDay}" }
        require(occurrenceKeys.distinct().size == occurrenceKeys.size) { "O backup contém ocorrências duplicadas." }
        val exceptionKeys = data.exceptions.map { "${it.recurrenceId}:${it.occurrenceDateEpochDay}" }
        require(exceptionKeys.distinct().size == exceptionKeys.size && data.exceptions.all { it.recurrenceId in recurrenceSet && it.reason.isNotBlank() }) { "Exceções de recorrência inválidas." }
        data.exceptions.forEach { requireValidDay(it.occurrenceDateEpochDay) }
        val paymentIds = data.payments.map { it.id }
        require(paymentIds.none(String::isBlank) && paymentIds.distinct().size == paymentIds.size) { "Pagamentos com identificadores inválidos ou repetidos." }
        data.payments.forEach { payment -> require(payment.expenseId in expenseSet && payment.amountCents > 0); requireValidDay(payment.paidAtEpochDay) }
        data.payments.groupBy { it.expenseId }.forEach { (expenseId, rows) ->
            val expense = checkNotNull(expenseById[expenseId])
            val paid = rows.fold(0L) { total, payment -> Math.addExact(total, payment.amountCents) }
            require(paid <= expense.amountCents) { "O total pago excede o valor da despesa ${expense.description}." }
        }
    }

    private fun requireValidDay(epochDay: Long) { require(runCatching { LocalDate.ofEpochDay(epochDay) }.isSuccess) { "Data fora do intervalo suportado." } }
    private fun csv(value: String): String {
        val dangerousPrefix = value.trimStart().firstOrNull()?.let { it in listOf('=', '+', '-', '@', '\t', '\r') } == true
        val safe = if (dangerousPrefix) "'$value" else value
        return "\"${safe.replace("\"", "\"\"")}\""
    }
    private fun String?.jsonValue(): Any = this ?: JSONObject.NULL
    private fun Long?.jsonValue(): Any = this ?: JSONObject.NULL
    private fun Int?.jsonValue(): Any = this ?: JSONObject.NULL

    private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> = (0 until length()).map { index -> getJSONObject(index).let(transform) }
    private fun JSONObject.requiredString(key: String): String = get(key) as? String ?: throw IllegalArgumentException("Campo '$key' inválido.")
    private fun JSONObject.requiredBoolean(key: String): Boolean = get(key) as? Boolean ?: throw IllegalArgumentException("Campo '$key' inválido.")
    private fun JSONObject.requiredLong(key: String): Long {
        val value = get(key) as? Number ?: throw IllegalArgumentException("Campo '$key' inválido.")
        val long = value.toLong()
        require(value.toDouble() == long.toDouble()) { "Campo '$key' deve ser inteiro." }
        return long
    }
    private fun JSONObject.requiredInt(key: String): Int = requiredLong(key).also { require(it in Int.MIN_VALUE..Int.MAX_VALUE) }.toInt()
    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else requiredString(key)
    private fun JSONObject.nullableLong(key: String): Long? = if (isNull(key)) null else requiredLong(key)

    private data class BackupData(
        val categories: List<CategoryEntity>, val recurrences: List<RecurrenceEntity>, val expenses: List<ExpenseEntity>,
        val exceptions: List<RecurrenceExceptionEntity>, val payments: List<PaymentEntity>,
    )

    companion object {
        const val FORMAT_VERSION = 1
        const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
    }
}
