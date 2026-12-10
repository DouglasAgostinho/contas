package br.com.ares.contas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.ares.contas.data.local.CategoryEntity
import br.com.ares.contas.data.local.ExpenseEntity
import br.com.ares.contas.data.local.PaymentEntity
import br.com.ares.contas.data.InitialScreen
import br.com.ares.contas.data.SeriesEditMode
import br.com.ares.contas.domain.*
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import br.com.ares.contas.notifications.ReminderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Início", Icons.Default.Home), Bills("bills", "Contas", Icons.AutoMirrored.Filled.List),
    Calendar("calendar", "Calendário", Icons.Default.DateRange), Reports("reports", "Relatórios", ReportsIcon),
}

private val ReportsIcon: ImageVector by lazy {
    ImageVector.Builder("Reports", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 3f); lineTo(5f, 3f); lineTo(5f, 21f); lineTo(3f, 21f); close()
            moveTo(8f, 13f); lineTo(12f, 13f); lineTo(12f, 21f); lineTo(8f, 21f); close()
            moveTo(15f, 8f); lineTo(19f, 8f); lineTo(19f, 21f); lineTo(15f, 21f); close()
            moveTo(21f, 3f); lineTo(23f, 3f); lineTo(23f, 21f); lineTo(21f, 21f); close()
        }
    }.build()
}

@Composable
fun ContasApp(state: MainUiState, viewModel: MainViewModel) {
    val initialRoute = viewModel.initialScreen().route
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val showBottom = route in Destination.entries.map { it.route }
    Scaffold(bottomBar = { if (showBottom) NavigationBar { Destination.entries.forEach { d ->
        NavigationBarItem(route == d.route, { nav.navigate(d.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true } }, { Icon(d.icon, null) }, label = { Text(d.label) })
    } } }) { padding ->
        NavHost(nav, initialRoute, Modifier.padding(padding)) {
            composable("home") { HomeScreen(state, onBills = { nav.navigate("bills") }, onAdd = { nav.navigate("expense/new") }, onSettings = { nav.navigate("settings") }, onSelectMonth = viewModel::selectMonth, onExpense = { nav.navigate("expense/detail/$it") }) }
            composable("bills") { BillsScreen(state, viewModel, onAdd = { nav.navigate("expense/new") }, onEdit = { nav.navigate("expense/detail/$it") }, onCategories = { nav.navigate("categories") }, onSettings = { nav.navigate("settings") }) }
            composable("calendar") { CalendarScreen(state, onSelectMonth = viewModel::selectMonth, onEdit = { nav.navigate("expense/detail/$it") }) }
            composable("reports") { ReportsScreen(state, onMonth = viewModel::selectMonth) }
            composable("settings") { SettingsScreen(viewModel, viewModel.reminderSettings(), viewModel.initialScreen(), onSave = viewModel::saveReminderSettings, onSaveInitialScreen = viewModel::saveInitialScreen, onBack = { nav.popBackStack() }) }
            composable("categories") { CategoriesScreen(state.allCategories, viewModel, onBack = { nav.popBackStack() }) }
            composable("expense/new") { ExpenseFormScreen(null, state, viewModel, onDone = { nav.popBackStack() }) }
            composable("expense/edit/{expenseId}", arguments = listOf(navArgument("expenseId") { type = NavType.StringType })) { ExpenseFormScreen(it.arguments?.getString("expenseId"), state, viewModel, onDone = { nav.popBackStack() }) }
            composable("expense/detail/{expenseId}", arguments = listOf(navArgument("expenseId") { type = NavType.StringType })) {
                val expenseId = it.arguments?.getString("expenseId").orEmpty()
                ExpenseDetailScreen(expenseId, viewModel, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("expense/edit/$expenseId") })
            }
        }
    }
}

@Composable private fun HomeScreen(state: MainUiState, onBills: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit, onSelectMonth: (YearMonth) -> Unit, onExpense: (String) -> Unit) {
    val monthExpenses = state.allExpenses.filter { YearMonth.from(LocalDate.ofEpochDay(it.dueDateEpochDay)) == state.selectedMonth }
    val summaries = state.paymentSummaries
    val total = monthExpenses.sumOf { it.amountCents }
    val paid = monthExpenses.sumOf { summaries[it.id]?.totalPaidCents ?: 0L }
    val pending = monthExpenses.sumOf { summaries[it.id]?.balanceCents ?: it.amountCents }
    val overdue = state.allExpenses.filter { summaries[it.id]?.overdue == true }.sumOf { summaries[it.id]?.balanceCents ?: 0L }
    val overdueCount = state.allExpenses.count { summaries[it.id]?.overdue == true }
    val pendingCount = monthExpenses.count { (summaries[it.id]?.balanceCents ?: it.amountCents) > 0 }
    val upcoming = state.allExpenses.filter { it.dueDateEpochDay >= LocalDate.now().toEpochDay() && (summaries[it.id]?.balanceCents ?: it.amountCents) > 0 }.sortedBy { it.dueDateEpochDay }.take(5)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("Contas a Pagar", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Visão geral das suas despesas", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Configurações") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onSelectMonth(state.selectedMonth.minusMonths(1)) }) { Text("‹") }
            Text("${state.selectedMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("pt", "BR")).replaceFirstChar { it.uppercase() }} ${state.selectedMonth.year}", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { onSelectMonth(state.selectedMonth.plusMonths(1)) }) { Text("›") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Previsto", Money.formatCents(total), Modifier.weight(1f))
            MetricCard("Pago", Money.formatCents(paid), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Pendente", Money.formatCents(pending), Modifier.weight(1f))
            MetricCard("Em atraso", Money.formatCents(overdue), Modifier.weight(1f), if (overdue > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        Text("$pendingCount pendente(s) neste mês · $overdueCount em atraso, incluindo meses anteriores", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBills, Modifier.weight(1f)) { Text("Ver contas") }
            Button(onClick = onAdd, Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text(" Nova despesa") }
        }
        Text("Próximos vencimentos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (upcoming.isEmpty()) Text("Nenhuma conta pendente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        upcoming.forEach { expense ->
            val balance = summaries[expense.id]?.balanceCents ?: expense.amountCents
            Card(Modifier.fillMaxWidth().clickable { onExpense(expense.id) }) { ListItem(headlineContent = { Text(expense.description) }, supportingContent = { Text(LocalDate.ofEpochDay(expense.dueDateEpochDay).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))) }, trailingContent = { Text(Money.formatCents(balance), color = MaterialTheme.colorScheme.primary) }) }
        }
    }
}

@Composable private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    Card(modifier) { Column(Modifier.padding(14.dp)) { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.SemiBold) } }
}

@Composable private fun CalendarScreen(state: MainUiState, onSelectMonth: (YearMonth) -> Unit, onEdit: (String) -> Unit) {
    var selectedDate by remember(state.selectedMonth) {
        mutableStateOf(LocalDate.now().takeIf { YearMonth.from(it) == state.selectedMonth } ?: state.selectedMonth.atDay(1))
    }
    val first = state.selectedMonth.atDay(1)
    val leadingBlanks = (first.dayOfWeek.value - 1) % 7
    val days = List(leadingBlanks) { null } + (1..state.selectedMonth.lengthOfMonth()).map { state.selectedMonth.atDay(it) }
    val expensesByDay = state.allExpenses.filter { YearMonth.from(LocalDate.ofEpochDay(it.dueDateEpochDay)) == state.selectedMonth }.groupBy { LocalDate.ofEpochDay(it.dueDateEpochDay) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Calendário mensal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onSelectMonth(state.selectedMonth.minusMonths(1)) }) { Text("‹ Anterior") }
            Text("${state.selectedMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("pt", "BR")).replaceFirstChar { it.uppercase() }} ${state.selectedMonth.year}", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onSelectMonth(state.selectedMonth.plusMonths(1)) }) { Text("Próximo ›") }
        }
        Row(Modifier.fillMaxWidth()) { listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom").forEach { Text(it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium) } }
        LazyVerticalGrid(GridCells.Fixed(7), modifier = Modifier.fillMaxWidth().height(318.dp)) {
            items(days.size) { index ->
                val date = days[index]
                if (date == null) Spacer(Modifier.height(52.dp)) else {
                    val hasDue = expensesByDay[date].orEmpty().isNotEmpty()
                    val isSelected = selectedDate == date
                    val accessibleLabel = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", java.util.Locale("pt", "BR"))) +
                        if (hasDue) ", ${expensesByDay[date].orEmpty().size} vencimento(s)" else ", sem vencimentos"
                    Card(
                        Modifier.padding(2.dp).height(48.dp).fillMaxWidth()
                            .semantics { contentDescription = accessibleLabel; selected = isSelected }
                            .clickable { selectedDate = date },
                        colors = CardDefaults.cardColors(containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
                    ) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium)
                            if (hasDue) Text("●", color = MaterialTheme.colorScheme.primary, fontSize = 8.sp, lineHeight = 8.sp)
                        }
                    }
                }
            }
        }
        Text(selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", java.util.Locale("pt", "BR"))), modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
        val selectedExpenses = expensesByDay[selectedDate].orEmpty()
        if (selectedExpenses.isEmpty()) Text("Nenhum vencimento neste dia.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(selectedExpenses, key = { it.id }) { expense ->
            Card(Modifier.fillMaxWidth().clickable { onEdit(expense.id) }) { ListItem(headlineContent = { Text(expense.description) }, supportingContent = { Text(state.allCategories.firstOrNull { it.id == expense.categoryId }?.name.orEmpty()) }, trailingContent = { Text(Money.formatCents(expense.amountCents)) }) }
        } }
    }
}

@Composable private fun ReportsScreen(state: MainUiState, onMonth: (YearMonth) -> Unit) {
    val selected = state.allExpenses.filter { YearMonth.from(LocalDate.ofEpochDay(it.dueDateEpochDay)) == state.selectedMonth }
    val previous = state.allExpenses.filter { YearMonth.from(LocalDate.ofEpochDay(it.dueDateEpochDay)) == state.selectedMonth.minusMonths(1) }
    val total = selected.sumOf { it.amountCents }
    val paid = selected.sumOf { state.paymentSummaries[it.id]?.totalPaidCents ?: 0L }
    val pending = selected.sumOf { state.paymentSummaries[it.id]?.balanceCents ?: it.amountCents }
    val categoryTotals = selected.groupBy { it.categoryId }.mapValues { (_, rows) -> rows.sumOf { it.amountCents } }.toList().sortedByDescending { it.second }
    val nameById = state.allCategories.associate { it.id to it.name }
    val expenseById = state.allExpenses.associateBy { it.id }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Relatórios", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMonth(state.selectedMonth.minusMonths(1)) }) { Text("‹ Anterior") }
            Text("${state.selectedMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("pt", "BR")).replaceFirstChar { it.uppercase() }} ${state.selectedMonth.year}", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onMonth(state.selectedMonth.plusMonths(1)) }) { Text("Próximo ›") }
        }
        MetricCard("Despesas previstas", Money.formatCents(total), Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Pago", Money.formatCents(paid), Modifier.weight(1f))
            MetricCard("Pendente", Money.formatCents(pending), Modifier.weight(1f))
        }
        Text("Comparativo mensal", style = MaterialTheme.typography.titleLarge)
        Text("${state.selectedMonth.minusMonths(1)}: ${Money.formatCents(previous.sumOf { it.amountCents })}")
        Text("${state.selectedMonth}: ${Money.formatCents(total)}")
        Text("Por categoria", style = MaterialTheme.typography.titleLarge)
        if (categoryTotals.isEmpty()) Text("Sem despesas para este mês.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        categoryTotals.forEach { (categoryId, amount) -> ListItem(headlineContent = { Text(nameById[categoryId] ?: "Sem categoria") }, trailingContent = { Text(Money.formatCents(amount)) }) }
        Text("Histórico de pagamentos", style = MaterialTheme.typography.titleLarge)
        val recentPayments = state.payments.sortedWith(compareByDescending<PaymentEntity> { it.paidAtEpochDay }.thenByDescending { it.createdAtEpochMillis }).take(12)
        if (recentPayments.isEmpty()) Text("Nenhum pagamento registrado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        recentPayments.forEach { payment ->
            val expense = expenseById[payment.expenseId]
            ListItem(headlineContent = { Text(expense?.description ?: "Despesa") }, supportingContent = { Text("Pago em ${LocalDate.ofEpochDay(payment.paidAtEpochDay).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}") }, trailingContent = { Text(Money.formatCents(payment.amountCents)) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun SettingsScreen(vm: MainViewModel, initial: ReminderSettings, initialStartScreen: InitialScreen, onSave: (ReminderSettings) -> Unit, onSaveInitialScreen: (InitialScreen) -> Unit, onBack: () -> Unit) {
    var settings by remember { mutableStateOf(initial) }
    var startScreen by remember { mutableStateOf(initialStartScreen) }
    var startScreenExpanded by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf("%02d:%02d".format(settings.hour, settings.minute)) }
    var message by remember { mutableStateOf("") }
    var restoringConfirmation by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        message = if (granted) "Permissão de notificações concedida." else "Notificações bloqueadas pelo Android. Você pode habilitá-las nas configurações do sistema."
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val backup = withContext(Dispatchers.IO) { vm.createBackupJson() }
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(backup.toByteArray(Charsets.UTF_8)) } ?: error("Não foi possível gravar o arquivo.") }
                message = "Backup JSON exportado."
            } catch (exception: Exception) { message = exception.message ?: "Falha ao exportar backup." }
            finally { busy = false }
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val csv = withContext(Dispatchers.IO) { vm.createReportCsv() }
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) } ?: error("Não foi possível gravar o arquivo.") }
                message = "Relatório CSV exportado."
            } catch (exception: Exception) { message = exception.message ?: "Falha ao exportar CSV." }
            finally { busy = false }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= br.com.ares.contas.data.BackupRepository.MAX_BACKUP_BYTES) { "O arquivo de backup excede o limite de 20 MB." }
                            output.write(buffer, 0, count)
                        }
                        output.toString(Charsets.UTF_8.name())
                    } ?: error("Não foi possível ler o arquivo selecionado.")
                }
                withContext(Dispatchers.IO) { vm.restoreBackupJson(json) }
                settings = vm.reminderSettings()
                startScreen = vm.initialScreen()
                time = "%02d:%02d".format(settings.hour, settings.minute)
                message = "Backup restaurado. Os dados anteriores foram substituídos."
                if (settings.enabled && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } catch (exception: Exception) { message = exception.message ?: "Backup inválido; os dados locais foram preservados." }
            finally { busy = false }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Voltar") }; Text("Configurações", style = MaterialTheme.typography.headlineSmall) }
        Text("O tema claro ou escuro acompanha o sistema.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Text("Tela inicial", style = MaterialTheme.typography.titleLarge)
        Text("Escolha qual tela será aberta ao iniciar o aplicativo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ExposedDropdownMenuBox(startScreenExpanded, { startScreenExpanded = it }) {
            OutlinedTextField(startScreen.label, {}, Modifier.menuAnchor().fillMaxWidth(), readOnly = true, label = { Text("Abrir ao iniciar") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(startScreenExpanded) })
            ExposedDropdownMenu(startScreenExpanded, { startScreenExpanded = false }) {
                InitialScreen.entries.forEach { option -> DropdownMenuItem(text = { Text(option.label) }, onClick = {
                    startScreen = option
                    startScreenExpanded = false
                    onSaveInitialScreen(option)
                    message = "Tela inicial definida: ${option.label}."
                }) }
            }
        }
        HorizontalDivider()
        Text("Lembretes locais", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(settings.enabled, { settings = settings.copy(enabled = it) }); Text("  Ativar lembretes") }
        ReminderOption("3 dias antes", settings.threeDaysBefore) { settings = settings.copy(threeDaysBefore = it) }
        ReminderOption("1 dia antes", settings.oneDayBefore) { settings = settings.copy(oneDayBefore = it) }
        ReminderOption("No dia do vencimento", settings.dueDate) { settings = settings.copy(dueDate = it) }
        OutlinedTextField(time, { time = it }, Modifier.fillMaxWidth(), label = { Text("Horário local (HH:mm)") }, singleLine = true)
        Text("O Android pode atrasar notificações para economizar bateria; horário exato não é garantido.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
        Button(onClick = {
            val parsed = runCatching { java.time.LocalTime.parse(time) }.getOrNull()
            if (parsed == null) message = "Informe um horário válido, como 09:00."
            else {
                val saved = settings.copy(hour = parsed.hour, minute = parsed.minute)
                onSave(saved)
                if (saved.enabled && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else message = "Configurações salvas."
            }
        }, Modifier.fillMaxWidth()) { Text("Salvar configurações") }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Backup e exportação", style = MaterialTheme.typography.titleLarge)
        Text("O backup inclui despesas, pagamentos, séries recorrentes, exceções, lembretes e tela inicial.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { exportJsonLauncher.launch("contas-backup.json") }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Exportar backup JSON") }
        OutlinedButton(onClick = { restoringConfirmation = true }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Restaurar backup JSON") }
        OutlinedButton(onClick = { exportCsvLauncher.launch("relatorio-contas.csv") }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("Exportar relatório CSV") }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
    }
    if (restoringConfirmation) AlertDialog(
        onDismissRequest = { restoringConfirmation = false },
        title = { Text("Substituir dados locais?") },
        text = { Text("A restauração substitui as categorias, despesas, pagamentos e recorrências atuais pelos dados do arquivo escolhido. Se o arquivo for inválido, os dados atuais serão mantidos.") },
        confirmButton = { TextButton(onClick = { restoringConfirmation = false; restoreLauncher.launch(arrayOf("application/json", "text/*")) }) { Text("Escolher backup") } },
        dismissButton = { TextButton(onClick = { restoringConfirmation = false }) { Text("Cancelar") } },
    )
}

@Composable private fun ReminderOption(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChecked(!checked) }, verticalAlignment = Alignment.CenterVertically) { Checkbox(checked, onChecked); Text(label) }
}

@Composable private fun BillsScreen(state: MainUiState, vm: MainViewModel, onAdd: () -> Unit, onEdit: (String) -> Unit, onCategories: () -> Unit, onSettings: () -> Unit, title: String = "Contas") {
    var deleteTarget by remember { mutableStateOf<ExpenseEntity?>(null) }
    var deleteError by remember { mutableStateOf("") }
    var paymentTarget by remember { mutableStateOf<ExpenseEntity?>(null) }
    var paymentError by remember { mutableStateOf("") }
    var cancelPaymentTarget by remember { mutableStateOf<ExpenseEntity?>(null) }
    var cancelPaymentError by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCategories) { Text("Categorias") }
                IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Configurações") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.selectMonth(state.selectedMonth.minusMonths(1)) }) { Text("‹ Anterior") }
            Text(state.selectedMonth.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("pt", "BR")).replaceFirstChar { it.uppercase() } + " ${state.selectedMonth.year}", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { vm.selectMonth(state.selectedMonth.plusMonths(1)) }) { Text("Próximo ›") }
        }
        OutlinedTextField(state.searchQuery, vm::search, Modifier.fillMaxWidth(), label = { Text("Pesquisar despesas") }, singleLine = true)
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(state.selectedCategoryId == null, { vm.filterCategory(null) }, label = { Text("Todas") }) }
            items(state.categories, key = { it.id }) { category -> FilterChip(state.selectedCategoryId == category.id, { vm.filterCategory(category.id) }, label = { Text(category.name) }) }
        }
        if (state.monthlyExpenses.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Text("Nenhuma despesa neste mês.") }
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(state.monthlyExpenses.sortedBy { it.dueDateEpochDay }, key = { it.id }) { expense ->
                SwipeExpenseCard(expense, state.allCategories.firstOrNull { it.id == expense.categoryId }?.name.orEmpty(), state.paymentSummaries[expense.id], onClick = { onEdit(expense.id) }, onDelete = { deleteError = ""; deleteTarget = expense }, onPay = { paymentError = ""; paymentTarget = expense }, onCancelPayment = { cancelPaymentError = ""; cancelPaymentTarget = expense })
            }
        }
        Button(onClick = onAdd, Modifier.fillMaxWidth().padding(vertical = 12.dp)) { Icon(Icons.Default.Add, null); Text("  Nova despesa avulsa") }
    }
    deleteTarget?.let { expense -> AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Excluir despesa?") }, text = { Column { Text("${expense.description} será removida permanentemente. Contas com pagamentos registrados não podem ser excluídas."); if (deleteError.isNotBlank()) Text(deleteError, color = MaterialTheme.colorScheme.error) } }, confirmButton = { TextButton(onClick = { vm.launchDeleteExpense(expense.id) { message -> if (message == null) deleteTarget = null else deleteError = message } }) { Text("Excluir") } }, dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") } }) }
    paymentTarget?.let { expense ->
        val balance = state.paymentSummaries[expense.id]?.balanceCents ?: expense.amountCents
        AlertDialog(
            onDismissRequest = { paymentTarget = null },
            title = { Text("Confirmar pagamento?") },
            text = { Column { Text("Registrar ${Money.formatCents(balance)} como pagamento de ${expense.description}?"); if (paymentError.isNotBlank()) Text(paymentError, color = MaterialTheme.colorScheme.error) } },
            confirmButton = { TextButton(enabled = balance > 0, onClick = { vm.launchSavePayment(expense.id, null, null, balance, LocalDate.now().toEpochDay()) { message -> if (message == null) paymentTarget = null else paymentError = message } }) { Text("Confirmar pagamento") } },
            dismissButton = { TextButton(onClick = { paymentTarget = null }) { Text("Cancelar") } },
        )
    }
    cancelPaymentTarget?.let { expense ->
        val totalPaid = state.paymentSummaries[expense.id]?.totalPaidCents ?: 0L
        AlertDialog(
            onDismissRequest = { cancelPaymentTarget = null },
            title = { Text("Cancelar pagamento?") },
            text = { Column { Text("Remover os pagamentos registrados de ${expense.description} (${Money.formatCents(totalPaid)}) e voltar a conta para não paga?"); if (cancelPaymentError.isNotBlank()) Text(cancelPaymentError, color = MaterialTheme.colorScheme.error) } },
            confirmButton = { TextButton(onClick = { vm.launchCancelExpensePayments(expense.id) { message -> if (message == null) cancelPaymentTarget = null else cancelPaymentError = message } }) { Text("Cancelar pagamento") } },
            dismissButton = { TextButton(onClick = { cancelPaymentTarget = null }) { Text("Manter paga") } },
        )
    }
}

@Composable private fun SwipeExpenseCard(
    expense: ExpenseEntity,
    category: String,
    summary: br.com.ares.contas.domain.ExpensePaymentSummary?,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onPay: () -> Unit,
    onCancelPayment: () -> Unit,
) {
    val isPaid = summary?.status == PaymentStatus.PAID
    val actionWidth = 72.dp
    val actionWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { actionWidth.toPx() }
    var dragOffset by remember(expense.id) { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(if (dragOffset < -actionWidthPx / 2) -actionWidthPx else 0f, label = "expense-swipe")
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            IconButton(onClick = { dragOffset = 0f; if (isPaid) onCancelPayment() else onPay() }, enabled = isPaid || (summary?.balanceCents ?: expense.amountCents) > 0, modifier = Modifier.width(actionWidth).fillMaxHeight()) {
                Icon(
                    if (isPaid) Icons.Default.Close else Icons.Default.Check,
                    contentDescription = if (isPaid) "Cancelar pagamento de ${expense.description}" else "Marcar ${expense.description} como paga",
                    tint = if (isPaid) Color(0xFF9C3434) else Color(0xFF287445),
                )
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .pointerInput(expense.id, actionWidthPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffset = (dragOffset + amount).coerceIn(-actionWidthPx, 0f)
                        },
                        onDragEnd = { dragOffset = if (dragOffset < -actionWidthPx / 2) -actionWidthPx else 0f },
                    )
                },
        ) {
            ExpenseCard(expense, category, summary, onClick, onDelete)
        }
    }
}

@Composable private fun ExpenseCard(expense: ExpenseEntity, category: String, summary: br.com.ares.contas.domain.ExpensePaymentSummary?, onClick: () -> Unit, onDelete: () -> Unit) {
    val isOverdue = summary?.overdue == true
    val isPaid = summary?.status == br.com.ares.contas.domain.PaymentStatus.PAID
    val darkTheme = isSystemInDarkTheme()
    val cardTint = when {
        isOverdue -> if (darkTheme) Color(0xFF442B30) else Color(0xFFFFEEEE)
        isPaid -> if (darkTheme) Color(0xFF263D31) else Color(0xFFEBF7EE)
        else -> MaterialTheme.colorScheme.surface
    }
    val statusColor = when {
        isOverdue -> if (darkTheme) Color(0xFFFFB4AB) else Color(0xFF9C3434)
        isPaid -> if (darkTheme) Color(0xFFA8D5B5) else Color(0xFF287445)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = cardTint)) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(expense.description, style = MaterialTheme.typography.titleMedium)
            Text("${LocalDate.ofEpochDay(expense.dueDateEpochDay).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))} · $category", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Saldo: ${Money.formatCents(summary?.balanceCents ?: expense.amountCents)}", style = MaterialTheme.typography.titleSmall, color = statusColor)
            Text(when {
                summary?.overdue == true -> "Vencida${if (summary.status == br.com.ares.contas.domain.PaymentStatus.PARTIAL) " · Parcialmente paga" else " · Pendente"}"
                summary?.status == br.com.ares.contas.domain.PaymentStatus.PAID -> "Paga"
                summary?.status == br.com.ares.contas.domain.PaymentStatus.PARTIAL -> "Parcialmente paga"
                else -> "Pendente"
            }, color = statusColor, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onDelete) { Text("Excluir") }
    } }
}

@Composable private fun ExpenseDetailScreen(
    expenseId: String,
    vm: MainViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    var expense by remember(expenseId) { mutableStateOf<ExpenseEntity?>(null) }
    var showPaymentForm by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var deletePayment by remember { mutableStateOf<PaymentEntity?>(null) }
    val paymentFlow = remember(expenseId) { vm.observePayments(expenseId) }
    val payments by paymentFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(expenseId) { expense = vm.loadExpense(expenseId) }
    val currentExpense = expense

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Voltar") }
            Text("Detalhes da conta", style = MaterialTheme.typography.headlineSmall)
        }
        if (currentExpense == null) {
            Text("Conta não encontrada.")
        } else {
            val summary = paymentSummary(currentExpense, payments)
            val darkTheme = isSystemInDarkTheme()
            val statusColor = when {
                summary.overdue -> if (darkTheme) Color(0xFFFFB4AB) else Color(0xFF9C3434)
                summary.status == br.com.ares.contas.domain.PaymentStatus.PAID -> if (darkTheme) Color(0xFFA8D5B5) else Color(0xFF287445)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(currentExpense.description, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Vencimento: ${LocalDate.ofEpochDay(currentExpense.dueDateEpochDay).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}")
            Text("Valor devido: ${Money.formatCents(currentExpense.amountCents)}")
            Text("Total pago: ${Money.formatCents(summary.totalPaidCents)}")
            Text("Saldo restante: ${Money.formatCents(summary.balanceCents)}", style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    summary.overdue -> "Vencida · ${when (summary.status) { br.com.ares.contas.domain.PaymentStatus.PENDING -> "Pendente"; br.com.ares.contas.domain.PaymentStatus.PARTIAL -> "Parcialmente paga"; br.com.ares.contas.domain.PaymentStatus.PAID -> "Paga" }}"
                    summary.status == br.com.ares.contas.domain.PaymentStatus.PENDING -> "Pendente"
                    summary.status == br.com.ares.contas.domain.PaymentStatus.PARTIAL -> "Parcialmente paga"
                    else -> "Paga"
                },
                color = statusColor,
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedButton(onClick = onEdit, Modifier.fillMaxWidth()) { Text("Editar conta") }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Histórico de pagamentos", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { editingPayment = null; showPaymentForm = true }, enabled = summary.balanceCents > 0) { Text("Registrar") }
            }
            if (payments.isEmpty()) Text("Nenhum pagamento registrado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            payments.forEach { payment ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Money.formatCents(payment.amountCents), style = MaterialTheme.typography.titleMedium)
                            Text("Pago em ${LocalDate.ofEpochDay(payment.paidAtEpochDay).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { editingPayment = payment; showPaymentForm = true }) { Text("Editar") }
                        TextButton(onClick = { deletePayment = payment }) { Text("Excluir") }
                    }
                }
            }
        }
    }
    if (showPaymentForm && currentExpense != null) {
        PaymentFormDialog(currentExpense, editingPayment, vm, onDismiss = { showPaymentForm = false; editingPayment = null })
    }
    deletePayment?.let { payment ->
        AlertDialog(
            onDismissRequest = { deletePayment = null },
            title = { Text("Excluir pagamento?") },
            text = { Text("O valor será devolvido ao saldo pendente da conta.") },
            confirmButton = { TextButton(onClick = { vm.launchDeletePayment(payment) { deletePayment = null } }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { deletePayment = null }) { Text("Cancelar") } },
        )
    }
}

@Composable private fun PaymentFormDialog(
    expense: ExpenseEntity,
    payment: PaymentEntity?,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val requestId = remember(payment?.id) { if (payment == null) java.util.UUID.randomUUID().toString() else null }
    var amount by remember(payment?.id) { mutableStateOf(payment?.let { Money.formatInput(it.amountCents) }.orEmpty()) }
    var date by remember(payment?.id) { mutableStateOf(payment?.let { LocalDate.ofEpochDay(it.paidAtEpochDay).toString() } ?: LocalDate.now().toString()) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (payment == null) "Registrar pagamento" else "Editar pagamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, label = { Text("Valor (R$)") }, singleLine = true)
                OutlinedTextField(date, { date = it }, label = { Text("Data do pagamento (AAAA-MM-DD)") }, singleLine = true)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val paidAtEpochDay = runCatching { LocalDate.parse(date).toEpochDay() }.getOrNull()
                saving = true
                vm.launchSavePayment(expense.id, payment?.id, requestId, Money.parseCents(amount), paidAtEpochDay) { message -> if (message == null) onDismiss() else { error = message; saving = false } }
            }) { Text(if (saving) "Salvando…" else "Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ExpenseFormScreen(id: String?, state: MainUiState, vm: MainViewModel, onDone: () -> Unit) {
    var description by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }; var categoryId by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }; var notes by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }; var loaded by remember { mutableStateOf(id == null) }
    var isRecurring by remember { mutableStateOf(false) }; var existingRecurring by remember { mutableStateOf(false) }; var frequency by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }; var editMode by remember { mutableStateOf(SeriesEditMode.THIS) }
    var amountMode by remember { mutableStateOf(br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT) }
    var installmentCount by remember { mutableStateOf("1") }
    var futureOccurrenceCount by remember { mutableStateOf("1") }
    var repeatIndefinitely by remember { mutableStateOf(true) }
    var occurrenceAmountCents by remember { mutableLongStateOf(0L) }
    var ruleAmountCents by remember { mutableLongStateOf(0L) }
    LaunchedEffect(id) {
        if (id != null) {
            vm.loadExpense(id)?.let { expense ->
                description = expense.description; amount = Money.formatInput(expense.amountCents); occurrenceAmountCents = expense.amountCents
                categoryId = expense.categoryId; date = LocalDate.ofEpochDay(expense.dueDateEpochDay).toString(); notes = expense.notes.orEmpty()
                existingRecurring = expense.recurrenceId != null; isRecurring = existingRecurring
            }
            vm.loadRecurrence(id)?.let { rule ->
                frequency = RecurrenceFrequency.valueOf(rule.frequency)
                amountMode = br.com.ares.contas.data.local.RecurrenceAmountMode.valueOf(rule.amountMode)
                installmentCount = rule.installmentCount?.toString() ?: "1"; ruleAmountCents = rule.amountCents
                futureOccurrenceCount = rule.futureOccurrenceCount?.toString() ?: "1"
                repeatIndefinitely = rule.amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT.name && rule.futureOccurrenceCount == null
            }
            loaded = true
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (id == null) "Nova despesa avulsa" else "Editar despesa", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Descrição") }, singleLine = true)
        OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(), label = { Text(when {
            isRecurring && !existingRecurring && amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS -> "Valor total a dividir (R$)"
            existingRecurring && amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS && editMode == SeriesEditMode.THIS -> "Valor desta parcela (R$)"
            existingRecurring && amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS -> "Valor total da série (R$)"
            else -> "Valor (R$)"
        }) }, singleLine = true)
        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded, { expanded = it }) {
            OutlinedTextField(state.categories.firstOrNull { it.id == categoryId }?.name.orEmpty(), { }, Modifier.menuAnchor().fillMaxWidth(), readOnly = true, label = { Text("Categoria") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
            ExposedDropdownMenu(expanded, { expanded = false }) { state.categories.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { categoryId = c.id; expanded = false }) } }
        }
        OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("Vencimento (AAAA-MM-DD)") }, singleLine = true)
        OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Observações (opcional)") }, minLines = 2)
        if (id == null || !existingRecurring) {
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(isRecurring, { isRecurring = it }, modifier = Modifier.semantics { contentDescription = "Repetir esta conta" }); Text("  Repetir esta conta") }
        } else {
            Text("Repetição ativa para esta conta", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        }
        if (isRecurring) {
            if (!existingRecurring) {
                Text("Como repetir o valor?", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().clickable { amountMode = br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT, { amountMode = br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT })
                    Text("Repetir o valor total")
                }
                Row(Modifier.fillMaxWidth().clickable { amountMode = br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS, { amountMode = br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS })
                    Text("Dividir em parcelas")
                }
                if (amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS) {
                    OutlinedTextField(installmentCount, { installmentCount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Quantidade de parcelas") }, singleLine = true)
                    Text("O valor será dividido em parcelas iguais; os centavos restantes ficam nas primeiras.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            var frequencyExpanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(frequencyExpanded, { frequencyExpanded = it }) {
                OutlinedTextField(frequency.name.lowercase().replaceFirstChar { it.uppercase() }, {}, Modifier.menuAnchor().fillMaxWidth(), enabled = !repeatIndefinitely || amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS, readOnly = true, label = { Text("Frequência") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(frequencyExpanded) })
                ExposedDropdownMenu(frequencyExpanded, { frequencyExpanded = false }) { RecurrenceFrequency.entries.forEach { option -> DropdownMenuItem(text = { Text(when(option) { RecurrenceFrequency.DAILY -> "Diária"; RecurrenceFrequency.WEEKLY -> "Semanal"; RecurrenceFrequency.MONTHLY -> "Mensal"; RecurrenceFrequency.YEARLY -> "Anual" }) }, onClick = { frequency = option; frequencyExpanded = false }) } }
            }
            if (amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(repeatIndefinitely, {
                        repeatIndefinitely = it
                        if (it) frequency = RecurrenceFrequency.MONTHLY
                    })
                    Text("Indefinida — repetir todos os meses futuros")
                }
                if (repeatIndefinitely) {
                    Text("Uma conta será criada a cada mês, sem limite de ocorrências.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    OutlinedTextField(futureOccurrenceCount, { futureOccurrenceCount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Quantidade de ocorrências futuras") }, singleLine = true)
                }
            }
            if (existingRecurring) {
                Text("Aplicar alterações:", style = MaterialTheme.typography.titleSmall)
                SeriesEditMode.entries.forEach { mode -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(editMode == mode, {
                    editMode = mode
                    if (amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.INSTALLMENTS) amount = Money.formatInput(if (mode == SeriesEditMode.THIS) occurrenceAmountCents else ruleAmountCents)
                }); Text(when(mode) { SeriesEditMode.THIS -> "Somente esta ocorrência"; SeriesEditMode.THIS_AND_FUTURE -> "Esta e as futuras"; SeriesEditMode.ENTIRE_SERIES -> "Toda a série" }) } }
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(enabled = loaded, onClick = {
            val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull()
            val cents = Money.parseCents(amount)
            val futureCount = futureOccurrenceCount.toIntOrNull()
            if (isRecurring && amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT && !repeatIndefinitely && (futureCount == null || futureCount <= 0)) error = "Informe uma quantidade positiva de ocorrências futuras."
            else if (parsedDate == null) error = "Informe uma data válida no formato AAAA-MM-DD."
            else {
                val draft = ExpenseDraft(description, cents, parsedDate.toEpochDay(), categoryId, notes)
                if (isRecurring) vm.launchSaveRecurringExpense(id, draft, frequency, editMode, amountMode, installmentCount.toIntOrNull(), futureCount.takeIf { amountMode == br.com.ares.contas.data.local.RecurrenceAmountMode.REPEAT_AMOUNT && !repeatIndefinitely }) { validation -> error = listOfNotNull(validation.descriptionError, validation.amountError, validation.categoryError).joinToString(" "); if (error.isBlank()) onDone() }
                else vm.launchSaveExpense(id, draft) { validation -> error = listOfNotNull(validation.descriptionError, validation.amountError, validation.categoryError).joinToString(" "); if (error.isBlank()) onDone() }
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Salvar") }
        TextButton(onClick = onDone, Modifier.fillMaxWidth()) { Text("Cancelar") }
    }
}

@Composable private fun CategoriesScreen(categories: List<CategoryEntity>, vm: MainViewModel, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }; var creating by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { TextButton(onClick = onBack) { Text("‹ Voltar") }; Text("Categorias", style = MaterialTheme.typography.headlineSmall) }
        Text("Categorias arquivadas continuam associadas às despesas antigas.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(Modifier.weight(1f)) { items(categories, key = { it.id }) { category -> ListItem(headlineContent = { Text(category.name) }, supportingContent = { Text(if (category.archived) "Arquivada" else "Ativa") }, trailingContent = { Row { TextButton(onClick = { editing = category; name = category.name; error = "" }) { Text("Renomear") }; TextButton(onClick = { vm.launchArchiveCategory(category.id, !category.archived) }) { Text(if (category.archived) "Restaurar" else "Arquivar") } } }) } }
        Button(onClick = { creating = true; editing = null; name = ""; error = "" }, Modifier.fillMaxWidth()) { Text("Adicionar categoria") }
    }
    if (creating || editing != null) AlertDialog(onDismissRequest = { creating = false; editing = null }, title = { Text(if (creating) "Nova categoria" else "Renomear categoria") }, text = { Column { OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true); if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error) } }, confirmButton = { TextButton(onClick = { vm.launchSaveCategory(editing?.id, name) { message -> if (message == null) { creating = false; editing = null } else error = message } }) { Text("Salvar") } }, dismissButton = { TextButton(onClick = { creating = false; editing = null }) { Text("Cancelar") } })
}

@Composable private fun SimpleScreen(title: String, text: String) { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) { Text(title, style = MaterialTheme.typography.headlineSmall); Text(text, modifier = Modifier.padding(top = 8.dp)) } }
