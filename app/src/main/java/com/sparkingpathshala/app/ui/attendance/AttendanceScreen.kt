package com.sparkingpathshala.app.ui.attendance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.data.local.AttendanceEntity
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.AppPrimaryButton
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import com.sparkingpathshala.app.utils.DateUtils

@Composable
fun AttendanceScreen(
    viewModel: DashboardViewModel,
    paddingValues: PaddingValues = PaddingValues(),
    onBack: () -> Unit
) {
    val attendance by viewModel.attendance.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.syncAttendance()
    }

    val uniqueMonths = remember(attendance) {
        val calendar = java.util.Calendar.getInstance()
        val currentYear = calendar.get(java.util.Calendar.YEAR)
        val currentMonth = calendar.get(java.util.Calendar.MONTH) + 1 // 1-based (1 to 12)
        val monthsFromLogs = attendance.mapNotNull { extractYearMonth(it.date) }
        val allCurrentYearMonths = (1..currentMonth).map { month ->
            "$currentYear-${month.toString().padStart(2, '0')}"
        }
        val filteredLogs = monthsFromLogs.filter { logYm ->
            val parts = logYm.split("-")
            if (parts.size >= 2) {
                val logYear = parts[0].toIntOrNull() ?: 0
                val logMonth = parts[1].toIntOrNull() ?: 0
                logYear < currentYear || (logYear == currentYear && logMonth <= currentMonth)
            } else {
                false
            }
        }
        (filteredLogs + allCurrentYearMonths).distinct().sortedDescending()
    }

    var selectedMonth by remember { mutableStateOf("All") }
    var sortOption by remember { mutableStateOf("Latest First") }
    var expandedDropdown by remember { mutableStateOf(false) }
    var expandedSort by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(15) }

    LaunchedEffect(selectedMonth, sortOption) {
        displayedLimit = 15
    }

    val filteredAttendance = remember(attendance, selectedMonth, sortOption) {
        val filtered = if (selectedMonth == "All") {
            attendance
        } else {
            attendance.filter { extractYearMonth(it.date) == selectedMonth }
        }
        when (sortOption) {
            "Oldest First" -> filtered.sortedBy { it.date }
            "Present First" -> filtered.sortedWith(compareByDescending<com.sparkingpathshala.app.data.local.AttendanceEntity> { it.isPresent }.thenByDescending { it.date })
            "Absent First" -> filtered.sortedWith(compareBy<com.sparkingpathshala.app.data.local.AttendanceEntity> { it.isPresent }.thenByDescending { it.date })
            else -> filtered.sortedByDescending { it.date }
        }
    }
    val paginatedAttendance = remember(filteredAttendance, displayedLimit) {
        filteredAttendance.take(displayedLimit)
    }

    val totalDays = filteredAttendance.size
    val presentDays = filteredAttendance.count { it.isPresent }
    val absentDays = totalDays - presentDays
    val percentage: Int? = if (totalDays > 0) {
        (presentDays.toFloat() / totalDays * 100).toInt()
    } else null

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Attendance Tracker",
                onNavigationClick = onBack
            )
        }
    ) { scaffoldPadding ->
        val effectiveBottomPadding = maxOf(
            scaffoldPadding.calculateBottomPadding(),
            paddingValues.calculateBottomPadding()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(
                    top = scaffoldPadding.calculateTopPadding(),
                    bottom = effectiveBottomPadding
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(16.dp),
                contentPadding = PaddingValues(bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Viewing: ${if (selectedMonth == "All") "All Months" else formatMonthYear(selectedMonth)}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box {
                                OutlinedButton(
                                    onClick = { expandedSort = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(sortOption, fontSize = 12.sp)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                DropdownMenu(
                                    expanded = expandedSort,
                                    onDismissRequest = { expandedSort = false }
                                ) {
                                    listOf("Latest First", "Oldest First", "Present First", "Absent First").forEach { opt ->
                                        DropdownMenuItem(
                                            text = { Text(opt, color = MaterialTheme.colorScheme.onSurface) },
                                            onClick = {
                                                sortOption = opt
                                                expandedSort = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box {
                                AppPrimaryButton(
                                    text = if (selectedMonth == "All") "All Months" else formatMonthYear(selectedMonth),
                                    onClick = { expandedDropdown = true }
                                )

                                DropdownMenu(
                                    expanded = expandedDropdown,
                                    onDismissRequest = { expandedDropdown = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Months") },
                                        onClick = {
                                            selectedMonth = "All"
                                            expandedDropdown = false
                                        }
                                    )
                                    uniqueMonths.forEach { yyyyMM ->
                                        DropdownMenuItem(
                                            text = { Text(formatMonthYear(yyyyMM)) },
                                            onClick = {
                                                selectedMonth = yyyyMM
                                                expandedDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Overall summary card
                item {
                    val successColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                    val errorColors = semanticSurfaceColors(SemanticTone.ERROR)
                    val summaryColor = when {
                        percentage == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        percentage >= 75 -> successColors.content
                        else -> errorColors.content
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Attendance Summary",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = percentage?.let { "$it%" } ?: "—",
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = summaryColor
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when {
                                    percentage == null -> "No attendance logs recorded yet."
                                    percentage >= 75 -> "Great! You satisfy the 75% attendance criteria."
                                    else -> "Warning: Attendance falls short of the required 75% criteria."
                                },
                                fontSize = 12.sp,
                                color = summaryColor,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "Present", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "$presentDays Days", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = successColors.content)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "Absent", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "$absentDays Days", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = errorColors.content)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "Total Days", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "$totalDays Days", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Daily Logs",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                if (filteredAttendance.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.CalendarToday,
                            title = "No Attendance Records",
                            subtitle = "No attendance logs have been recorded for ${if (selectedMonth == "All") "this academic session" else formatMonthYear(selectedMonth)} yet.",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp)
                        )
                    }
                } else {
                    items(paginatedAttendance, key = { it.date }, contentType = { "attendance" }) { record ->
                        AttendanceItemRow(record = record)
                    }
                    if (filteredAttendance.size > displayedLimit) {
                        item {
                            AppPrimaryButton(
                                onClick = { displayedLimit += 15 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text("Load More (${filteredAttendance.size - displayedLimit} remaining)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AttendanceItemRow(record: AttendanceEntity) {
    val tone = if (record.isPresent) SemanticTone.SUCCESS else SemanticTone.ERROR
    val colors = semanticSurfaceColors(tone)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            color = colors.container,
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (record.isPresent) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = colors.content,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = DateUtils.formatReadableDate(record.date, record.date),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = record.remarks.ifBlank { if (record.isPresent) "Regular Attendance" else "Absent" },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AppStatusBadge(
                text = if (record.isPresent) "PRESENT" else "ABSENT",
                tone = tone
            )
        }
    }
}

private fun formatMonthYear(yyyyMM: String): String {
    if (yyyyMM.length < 7) return yyyyMM
    val parts = yyyyMM.split("-")
    if (parts.size < 2) return yyyyMM
    val year = parts[0]
    val monthName = when (parts[1]) {
        "01" -> "January"
        "02" -> "February"
        "03" -> "March"
        "04" -> "April"
        "05" -> "May"
        "06" -> "June"
        "07" -> "July"
        "08" -> "August"
        "09" -> "September"
        "10" -> "October"
        "11" -> "November"
        "12" -> "December"
        else -> parts[1]
    }
    return "$monthName $year"
}

private fun extractYearMonth(dateStr: String): String? {
    val clean = dateStr.trim()
    val parts = if (clean.contains("-")) {
        clean.split("-")
    } else if (clean.contains("/")) {
        clean.split("/")
    } else {
        return null
    }
    if (parts.size >= 3) {
        val first = parts[0]
        val second = parts[1]
        val third = parts[2]
        if (first.length == 4 && first.all { it.isDigit() }) {
            return "$first-${second.padStart(2, '0')}"
        } else if (third.length == 4 && third.all { it.isDigit() }) {
            return "$third-${second.padStart(2, '0')}"
        }
    } else if (parts.size == 2) {
        val first = parts[0]
        val second = parts[1]
        if (first.length == 4 && first.all { it.isDigit() }) {
            return "$first-${second.padStart(2, '0')}"
        }
    }
    return null
}
