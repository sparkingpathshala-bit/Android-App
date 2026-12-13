package com.sparkingpathshala.app.ui.results

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.common.EmptyStateView
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.SparkingIconBox
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import com.sparkingpathshala.app.utils.DateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val results by viewModel.results.collectAsState()
    val attendance by viewModel.attendance.collectAsState()
    val user by viewModel.user.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.syncResults()
    }

    var selectedMonth by remember { mutableStateOf("All Months") }
    var expandedMonth by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf("Latest First") }
    var expandedSort by remember { mutableStateOf(false) }
    var displayedLimit by remember { mutableIntStateOf(15) }

    LaunchedEffect(selectedMonth, sortOption) {
        displayedLimit = 15
    }

    val months = listOf(
        "All Months", "January", "February", "March", "April", "May",
        "June", "July", "August", "September", "October", "November", "December"
    )

    // Dynamic Overall calculations
    val attendancePercentage: Int? = remember(attendance) {
        val totalDays = attendance.size
        val presentDays = attendance.count { it.isPresent }
        if (totalDays > 0) (presentDays.toFloat() / totalDays * 100).toInt() else null
    }

    val averageScore: Int? = remember(results) {
        val validResults = results.filter { it.maxMarks > 0 }
        if (validResults.isNotEmpty()) {
            (validResults.sumOf { it.marksObtained / it.maxMarks } / validResults.size * 100).toInt()
        } else null
    }

    val filteredResults = remember(results, selectedMonth, sortOption) {
        val byMonth = if (selectedMonth == "All Months") {
            results
        } else {
            val monthIndex = months.indexOf(selectedMonth)
            val monthStr = String.format(java.util.Locale.US, "-%02d-", monthIndex)
            results.filter { it.date.contains(monthStr) }
        }
        when (sortOption) {
            "Highest %" -> byMonth.sortedByDescending { if (it.maxMarks > 0) it.marksObtained / it.maxMarks else 0.0 }
            "Subject A-Z" -> byMonth.sortedBy { it.subject.lowercase() }
            else -> byMonth.sortedByDescending { it.date }
        }
    }
    val paginatedResults = remember(filteredResults, displayedLimit) {
        filteredResults.take(displayedLimit)
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Results & Performance",
                onNavigationClick = onBack
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
            ) {
                // Welcome and class info header
                item {
                    Column {
                        Text(
                            text = "Welcome back, ${user?.name ?: "Student"}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Class: ${user?.classLevel ?: "Class 10"} • Roll: ${user?.rollNo ?: "SP-000"} • ",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AppStatusBadge(text = "ACTIVE", tone = SemanticTone.SUCCESS)
                        }
                    }
                }

                // Overall Performance Card with side-by-side circular charts
                item {
                    val successColor = semanticSurfaceColors(SemanticTone.SUCCESS).content
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Overall Performance",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = "Real-time visualization mapping academic exam percentages against attendance consistency.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Circle 1: Attendance Ratio
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(80.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { (attendancePercentage ?: 0) / 100f },
                                            color = successColor,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            strokeWidth = 7.dp,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Text(
                                            text = attendancePercentage?.let { "$it%" } ?: "—",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Attendance Ratio",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Circle 2: Academic Avg Score
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(80.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { (averageScore ?: 0) / 100f },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            strokeWidth = 7.dp,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Text(
                                            text = averageScore?.let { "$it%" } ?: "—",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Academic Score",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Weekly Test Results section with Month filter dropdown
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Weekly Test Results",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.clickable { expandedSort = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = sortOption, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = expandedSort,
                                    onDismissRequest = { expandedSort = false }
                                ) {
                                    listOf("Latest First", "Highest %", "Subject A-Z").forEach { opt ->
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
                            // Dropdown filter box
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.clickable { expandedMonth = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = selectedMonth, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                }

                                DropdownMenu(
                                    expanded = expandedMonth,
                                    onDismissRequest = { expandedMonth = false }
                                ) {
                                    months.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m) },
                                            onClick = {
                                                selectedMonth = m
                                                expandedMonth = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // List of filtered results
                if (filteredResults.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Assessment,
                            title = "No Results Found",
                            subtitle = "No test results recorded for $selectedMonth yet.",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp)
                        )
                    }
                } else {
                    items(paginatedResults, key = { it.id }, contentType = { "result" }) { result ->
                        val rawPercentage = (result.marksObtained / result.maxMarks * 100)
                        val percentageStr = if (rawPercentage % 1.0 == 0.0) rawPercentage.toInt().toString() else String.format(java.util.Locale.US, "%.1f", rawPercentage)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    SparkingIconBox(
                                        icon = Icons.Default.Assessment,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.primary,
                                        boxSize = 40.dp,
                                        iconSize = 22.dp,
                                        cornerRadius = 12.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = result.subject,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val marksObtainedStr = if (result.marksObtained % 1.0 == 0.0) result.marksObtained.toInt().toString() else result.marksObtained.toString()
                                        val maxMarksStr = if (result.maxMarks % 1.0 == 0.0) result.maxMarks.toInt().toString() else result.maxMarks.toString()
                                        Text(
                                            text = "Marks: $marksObtainedStr/$maxMarksStr (${result.examType})",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                
                                Column(horizontalAlignment = Alignment.End) {
                                    val scoreTone = when {
                                        rawPercentage >= 80 -> SemanticTone.SUCCESS
                                        rawPercentage >= 50 -> SemanticTone.WARNING
                                        else -> SemanticTone.ERROR
                                    }
                                    AppStatusBadge(
                                        text = "$percentageStr%",
                                        tone = scoreTone
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = DateUtils.formatReadableDate(result.date, result.date),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (filteredResults.size > displayedLimit) {
                        item {
                            com.sparkingpathshala.app.ui.theme.AppPrimaryButton(
                                onClick = { displayedLimit += 15 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text("Load More (${filteredResults.size - displayedLimit} remaining)")
                            }
                        }
                    }
                }
            }
        }
    }
}
