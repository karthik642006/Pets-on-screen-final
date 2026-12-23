package com.petsonscreen.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import com.petsonscreen.app.ui.theme.PetButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.petsonscreen.app.ui.theme.PetTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmTimeHelper
import com.petsonscreen.app.model.MedicineItem
import com.petsonscreen.app.model.MessageBoardItem
import com.petsonscreen.app.model.TaskItem
import com.petsonscreen.app.ui.components.AssistantCalendarCard
import com.petsonscreen.app.ui.components.CompactClockBanner
import com.petsonscreen.app.ui.components.RealTimeAlarmPickerDialog
import com.petsonscreen.app.ui.components.RealTimeClockCard
import com.petsonscreen.app.ui.components.SimpleClockTimePickerDialog
import com.petsonscreen.app.ui.components.rememberCurrentDateTime
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.EditorialSerifFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import com.petsonscreen.app.viewmodel.MainViewModel
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun LifeAssistantDashboardScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val medicines by viewModel.medicines.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val boards by viewModel.boards.collectAsStateWithLifecycle()
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val logs by viewModel.activityLogs.collectAsStateWithLifecycle()

    val now = rememberCurrentDateTime()
    val today = now.toLocalDate()
    var is24Hour by remember { mutableStateOf(false) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var alarmPickerDate by remember { mutableStateOf(today) }

    var activeTab by remember { mutableStateOf("Overview") }
    var showAddMedicineDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddBoardDialog by remember { mutableStateOf(false) }
    var showAddAlarmDialog by remember { mutableStateOf(false) }

    val openAlarmPicker: (LocalDate) -> Unit = { date ->
        alarmPickerDate = date
        showAddAlarmDialog = true
    }

    val completedTasksCount = tasks.count { it.isCompleted }
    val taskProgress = if (tasks.isNotEmpty()) completedTasksCount.toFloat() / tasks.size.toFloat() else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PetColors.CanvasBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pet Life Assistant",
                    style = MaterialTheme.typography.displaySmall
                )
                Text(
                    text = "Smart companion reminders, medicine schedules & message boards",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetColors.SecondaryMuted
                )
            }

            // Tabs Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf("Overview", "Calendar", "Medicines", "Tasks", "Message Boards", "Alarms", "Activity")
                tabs.forEach { tab ->
                    val isSelected = activeTab == tab
                    FilterChip(
                        selected = isSelected,
                        onClick = { activeTab = tab },
                        label = { Text(tab, fontFamily = CleanSansFamily, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PetColors.ChampagneTint,
                            selectedLabelColor = PetColors.ObsidianInk
                        ),
                        modifier = Modifier.testTag("tab_$tab")
                    )
                }
            }

            when (activeTab) {
                "Overview" -> {
                    OverviewTabContent(
                        now = now,
                        is24Hour = is24Hour,
                        onToggle24Hour = { is24Hour = !is24Hour },
                        onSetAlarmClick = { openAlarmPicker(selectedDate) },
                        taskProgress = taskProgress,
                        completedTasksCount = completedTasksCount,
                        totalTasks = tasks.size,
                        medicines = medicines,
                        boards = boards,
                        alarms = alarms,
                        onAddMedicine = { showAddMedicineDialog = true },
                        onAddTask = { showAddTaskDialog = true },
                        onAddBoard = { showAddBoardDialog = true },
                        onNavigateTab = { activeTab = it }
                    )
                }
                "Calendar" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        RealTimeClockCard(
                            now = now,
                            is24Hour = is24Hour,
                            onToggle24Hour = { is24Hour = !is24Hour },
                            onSetAlarmClick = { openAlarmPicker(selectedDate) }
                        )
                        AssistantCalendarCard(
                            displayedMonth = displayedMonth,
                            selectedDate = selectedDate,
                            today = today,
                            alarms = alarms,
                            onChangeMonth = { displayedMonth = it },
                            onSelectDate = { selectedDate = it },
                            onSetAlarmForDate = { date -> openAlarmPicker(date) }
                        )
                    }
                }
                "Medicines" -> {
                    MedicinesTabContent(
                        medicines = medicines,
                        onAddClick = { showAddMedicineDialog = true },
                        onUpdateStatus = { id, status -> viewModel.updateMedicineStatus(id, status) },
                        onDelete = { viewModel.deleteMedicine(it) }
                    )
                }
                "Tasks" -> {
                    TasksTabContent(
                        tasks = tasks,
                        onAddClick = { showAddTaskDialog = true },
                        onToggle = { viewModel.toggleTaskComplete(it) },
                        onDelete = { viewModel.deleteTask(it) }
                    )
                }
                "Message Boards" -> {
                    MessageBoardsTabContent(
                        boards = boards,
                        onAddClick = { showAddBoardDialog = true },
                        onSetActive = { viewModel.setActiveBoard(it) },
                        onDelete = { viewModel.deleteBoard(it) }
                    )
                }
                "Alarms" -> {
                    AlarmsTabContent(
                        now = now,
                        is24Hour = is24Hour,
                        alarms = alarms,
                        onAddClick = { openAlarmPicker(selectedDate) },
                        onToggle = { viewModel.toggleAlarm(it) },
                        onDelete = { viewModel.deleteAlarm(it) }
                    )
                }
                "Activity" -> {
                    ActivityTabContent(logs = logs)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Dialogs
    if (showAddMedicineDialog) {
        AddMedicineDialog(
            is24Hour = is24Hour,
            onDismiss = { showAddMedicineDialog = false },
            onSave = {
                viewModel.addMedicine(it)
                showAddMedicineDialog = false
            }
        )
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onSave = {
                viewModel.addTask(it)
                showAddTaskDialog = false
            }
        )
    }

    if (showAddBoardDialog) {
        AddMessageBoardDialog(
            onDismiss = { showAddBoardDialog = false },
            onSave = {
                viewModel.addBoard(it)
                showAddBoardDialog = false
            }
        )
    }

    if (showAddAlarmDialog) {
        RealTimeAlarmPickerDialog(
            initialDate = alarmPickerDate,
            is24Hour = is24Hour,
            now = now,
            onDismiss = { showAddAlarmDialog = false },
            onSave = {
                viewModel.addAlarm(it)
                AlarmTimeHelper.parseIsoDate(it.date)?.let { savedDate ->
                    selectedDate = savedDate
                    displayedMonth = YearMonth.from(savedDate)
                }
                showAddAlarmDialog = false
            }
        )
    }
}

@Composable
private fun OverviewTabContent(
    now: java.time.LocalDateTime,
    is24Hour: Boolean,
    onToggle24Hour: () -> Unit,
    onSetAlarmClick: () -> Unit,
    taskProgress: Float,
    completedTasksCount: Int,
    totalTasks: Int,
    medicines: List<MedicineItem>,
    boards: List<MessageBoardItem>,
    alarms: List<AlarmReminderItem>,
    onAddMedicine: () -> Unit,
    onAddTask: () -> Unit,
    onAddBoard: () -> Unit,
    onNavigateTab: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Live Real-Time Clock Card
        RealTimeClockCard(
            now = now,
            is24Hour = is24Hour,
            onToggle24Hour = onToggle24Hour,
            onSetAlarmClick = onSetAlarmClick,
            onOpenCalendarClick = { onNavigateTab("Calendar") }
        )

        // Daily Progress Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PetColors.ChampagneTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.TaskAlt, null, tint = PetColors.GoldInk, modifier = Modifier.size(20.dp))
                        }
                        Text("Daily Task Progress", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        text = "$completedTasksCount / $totalTasks completed",
                        style = TabularNumberStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PetColors.SecondaryMuted)
                    )
                }

                LinearProgressIndicator(
                    progress = { taskProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = PetColors.ChampagneGold,
                    trackColor = PetColors.StageBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PetTextButton(onClick = { onNavigateTab("Tasks") }) {
                        Text("View all tasks →", color = PetColors.ObsidianInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                title = "Add Med",
                icon = Icons.Filled.MedicalServices,
                modifier = Modifier.weight(1f),
                onClick = onAddMedicine
            )
            QuickActionButton(
                title = "New Task",
                icon = Icons.Filled.TaskAlt,
                modifier = Modifier.weight(1f),
                onClick = onAddTask
            )
            QuickActionButton(
                title = "New Board",
                icon = Icons.Filled.Palette,
                modifier = Modifier.weight(1f),
                onClick = onAddBoard
            )
        }

        // Active Message Boards Preview
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active Message Boards (${boards.size})", style = MaterialTheme.typography.titleLarge)
                    PetTextButton(onClick = { onNavigateTab("Message Boards") }) {
                        Text("Studio", color = PetColors.GoldInk, fontWeight = FontWeight.SemiBold)
                    }
                }

                val activeBoard = boards.find { it.isActiveBoard } ?: boards.firstOrNull()
                if (activeBoard != null) {
                    MessageBoardPreviewCard(board = activeBoard)
                } else {
                    Text("No message boards created yet. Tap Studio to design one.", style = MaterialTheme.typography.bodyMedium, color = PetColors.SecondaryMuted)
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = PetColors.CardSurface,
        modifier = modifier
            .border(1.5.dp, PetColors.ControlBorder, RoundedCornerShape(16.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, tint = PetColors.GoldInk, modifier = Modifier.size(22.dp))
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MessageBoardPreviewCard(board: MessageBoardItem) {
    val bgCol = when (board.theme) {
        "Fire" -> Color(0xFFD32F2F)
        "Ice" -> Color(0xFF0288D1)
        "Floral" -> Color(0xFFC2185B)
        "Wooden" -> Color(0xFF5D4037)
        "Neon" -> Color(0xFF00E676)
        else -> PetColors.ObsidianInk
    }
    val font = when (board.fontStyle) {
        "Serif" -> EditorialSerifFamily
        else -> CleanSansFamily
    }
    val align = when (board.alignment) {
        "Left" -> TextAlign.Start
        "Right" -> TextAlign.End
        else -> TextAlign.Center
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgCol,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(board.title, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (board.isActiveBoard) {
                    Text("● ACTIVE", color = PetColors.ChampagneGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = board.content,
                color = Color.White,
                fontFamily = font,
                fontSize = board.textSizeSp.sp,
                textAlign = align,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MedicinesTabContent(
    medicines: List<MedicineItem>,
    onAddClick: () -> Unit,
    onUpdateStatus: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Medication Schedules", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
            PetButton(
                onClick = onAddClick,
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Med")
            }
        }

        if (medicines.isEmpty()) {
            Text("No medicines scheduled.", style = MaterialTheme.typography.bodyMedium, color = PetColors.SecondaryMuted)
        } else {
            medicines.forEach { med ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PetColors.CardSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(med.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${med.dosage} • ${med.time} (${med.frequency})", style = MaterialTheme.typography.bodySmall, color = PetColors.SecondaryMuted)
                            }
                            IconButton(onClick = { onDelete(med.id) }) {
                                Icon(Icons.Filled.Delete, "Delete medicine", tint = PetColors.DestructiveRed)
                            }
                        }

                        if (med.instructions.isNotBlank()) {
                            Text("Instructions: ${med.instructions}", style = MaterialTheme.typography.bodySmall, color = PetColors.ObsidianInk)
                        }

                        PetButton(
                            onClick = { onUpdateStatus(med.id, "Taken") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF166534), contentColor = Color.White
                            )
                        ) {
                            Text("Mark as taken")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PetOutlinedButton(
                                onClick = { onUpdateStatus(med.id, "Snoozed") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Snooze") }
                            PetOutlinedButton(
                                onClick = { onUpdateStatus(med.id, "Skipped") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Skip") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksTabContent(
    tasks: List<TaskItem>,
    onAddClick: () -> Unit,
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Task Manager", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
            PetButton(
                onClick = onAddClick,
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Task")
            }
        }

        if (tasks.isEmpty()) {
            Text("No tasks added yet.", style = MaterialTheme.typography.bodyMedium, color = PetColors.SecondaryMuted)
        } else {
            tasks.forEach { task ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PetColors.CardSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = { onToggle(task.id) }
                            )
                            Column {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (task.isCompleted) PetColors.SecondaryMuted else PetColors.ObsidianInk
                                )
                                if (task.description.isNotBlank()) {
                                    Text(task.description, style = MaterialTheme.typography.bodySmall, color = PetColors.SecondaryMuted)
                                }
                            }
                        }
                        IconButton(onClick = { onDelete(task.id) }) {
                            Icon(Icons.Filled.Delete, "Delete task", tint = PetColors.DestructiveRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBoardsTabContent(
    boards: List<MessageBoardItem>,
    onAddClick: () -> Unit,
    onSetActive: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Message Board Studio", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
            PetButton(
                onClick = onAddClick,
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Create Board")
            }
        }

        boards.forEach { board ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MessageBoardPreviewCard(board = board)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!board.isActiveBoard) {
                        PetTextButton(onClick = { onSetActive(board.id) }) {
                            Text("Set Active", color = PetColors.GoldInk, fontWeight = FontWeight.Bold)
                        }
                    }
                    PetTextButton(onClick = { onDelete(board.id) }) {
                        Text("Delete", color = PetColors.DestructiveRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmsTabContent(
    now: java.time.LocalDateTime,
    is24Hour: Boolean,
    alarms: List<AlarmReminderItem>,
    onAddClick: () -> Unit,
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CompactClockBanner(
            now = now,
            is24Hour = is24Hour,
            onSetAlarmClick = onAddClick
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Alarms & Reminders", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
            PetButton(
                onClick = onAddClick,
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("alarms_add_reminder_button")
            ) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Set Alarm")
            }
        }

        if (alarms.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PetColors.CardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = PetColors.GoldInk,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "No alarms scheduled yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = PetColors.ObsidianInk
                    )
                    Text(
                        text = "Tap Set Alarm to pick a time on the live clock and calendar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetColors.SecondaryMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            alarms.forEach { alarm ->
                val nextTrigger = remember(alarm, now.minute, now.hour, now.toLocalDate()) {
                    if (alarm.enabled) {
                        AlarmTimeHelper.nextTriggerDateTime(
                            timeString = alarm.time,
                            isoDate = alarm.date,
                            recurring = alarm.recurring,
                            now = now
                        )
                    } else null
                }
                val countdown = nextTrigger?.let { AlarmTimeHelper.formatCountdown(it, now) }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = PetColors.CardSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (alarm.enabled) PetColors.ChampagneBorder else PetColors.HairlineBorder,
                            RoundedCornerShape(18.dp)
                        )
                        .testTag("alarm_card_${alarm.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = alarm.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (alarm.enabled) PetColors.ObsidianInk else PetColors.SecondaryMuted
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = alarm.time,
                                    style = TabularNumberStyle.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (alarm.enabled) PetColors.ChampagneGold else PetColors.SubtleNumbers
                                    )
                                )
                                if (countdown != null) {
                                    Text(
                                        text = "· $countdown",
                                        style = TabularNumberStyle.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PetColors.SecondaryMuted
                                        )
                                    )
                                }
                            }
                            Text(
                                text = "${AlarmTimeHelper.formatAlarmSubtitle(alarm)} · ${alarm.sound}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PetColors.SecondaryMuted
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = alarm.enabled, onCheckedChange = { onToggle(alarm.id) })
                            IconButton(onClick = { onDelete(alarm.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete alarm", tint = PetColors.SecondaryMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityTabContent(logs: List<com.petsonscreen.app.model.ActivityLogEntry>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Activity History", style = MaterialTheme.typography.titleLarge)
        if (logs.isEmpty()) {
            Text("No activity logged yet.", style = MaterialTheme.typography.bodyMedium, color = PetColors.SecondaryMuted)
        } else {
            logs.forEach { log ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PetColors.CardSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(log.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (log.detail.isNotBlank()) {
                            Text(log.detail, fontSize = 12.sp, color = PetColors.SecondaryMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddMedicineDialog(
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onSave: (MedicineItem) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var dosage by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("09:00 AM") }
    var instructions by remember { mutableStateOf("") }
    var showClockPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PetColors.CardSurface,
        title = { Text("Add Medication") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Medicine Name") }, singleLine = true)
                OutlinedTextField(value = dosage, onValueChange = { dosage = it }, label = { Text("Dosage (e.g., 1 tablet)") }, singleLine = true)
                OutlinedTextField(
                    value = time,
                    onValueChange = { time = it },
                    label = { Text("Time (e.g., 08:00 AM)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { showClockPicker = true },
                            modifier = Modifier.testTag("medicine_pick_time_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessTime,
                                contentDescription = "Pick time on clock",
                                tint = PetColors.GoldInk
                            )
                        }
                    }
                )
                OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Instructions") }, singleLine = true)
            }
        },
        confirmButton = {
            PetButton(
                onClick = { if (name.isNotBlank()) onSave(MedicineItem(name = name, dosage = dosage.ifBlank { "1 dose" }, time = time, instructions = instructions)) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk)
            ) { Text("Save") }
        },
        dismissButton = { PetTextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showClockPicker) {
        SimpleClockTimePickerDialog(
            initialTime = time,
            is24Hour = is24Hour,
            onDismiss = { showClockPicker = false },
            onTimeSelected = { picked ->
                time = picked
                showClockPicker = false
            }
        )
    }
}

@Composable
private fun AddTaskDialog(onDismiss: () -> Unit, onSave: (TaskItem) -> Unit) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PetColors.CardSurface,
        title = { Text("New Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task Title") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
            }
        },
        confirmButton = {
            PetButton(
                onClick = { if (title.isNotBlank()) onSave(TaskItem(title = title, description = desc)) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk)
            ) { Text("Save") }
        },
        dismissButton = { PetTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddMessageBoardDialog(onDismiss: () -> Unit, onSave: (MessageBoardItem) -> Unit) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var theme by remember { mutableStateOf("RoyalGold") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PetColors.CardSurface,
        title = { Text("Create Message Board") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Board Title") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Message Content") })
                Text("Theme: $theme", fontSize = 12.sp, color = PetColors.SecondaryMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("RoyalGold", "Fire", "Ice", "Floral", "Wooden", "Neon").forEach { th ->
                        FilterChip(
                            selected = theme == th,
                            onClick = { theme = th },
                            label = { Text(th, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            PetButton(
                onClick = { if (title.isNotBlank() && content.isNotBlank()) onSave(MessageBoardItem(title = title, content = content, theme = theme)) },
                enabled = title.isNotBlank() && content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk)
            ) { Text("Save & Publish") }
        },
        dismissButton = { PetTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

