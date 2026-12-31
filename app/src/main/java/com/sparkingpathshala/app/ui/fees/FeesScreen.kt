package com.sparkingpathshala.app.ui.fees

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.sparkingpathshala.app.data.local.FeeEntity
import com.sparkingpathshala.app.data.remote.TransactionResponse
import com.sparkingpathshala.app.security.SecurityUtils
import com.sparkingpathshala.app.ui.common.AppTopBar
import com.sparkingpathshala.app.ui.dashboard.DashboardViewModel
import com.sparkingpathshala.app.ui.theme.*

data class StatusColor(val text: Color, val bg: Color, val border: Color)

@Composable
fun getStatusColors(status: String): StatusColor {
    val tone = when (status.lowercase()) {
        "paid" -> SemanticTone.SUCCESS
        "partially paid" -> SemanticTone.WARNING
        "adjusted / waiver", "waiver" -> SemanticTone.INFO
        "pending approval", "pending" -> SemanticTone.INFO
        else -> SemanticTone.ERROR
    }
    val colors = semanticSurfaceColors(tone)
    return StatusColor(text = colors.content, bg = colors.container, border = colors.border)
}

internal fun encodeUpiQrMatrix(upiUri: String): BitMatrix? {
    if (upiUri.isBlank()) return null
    return try {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        QRCodeWriter().encode(upiUri, BarcodeFormat.QR_CODE, 0, 0, hints)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun UpiQrCode(upiUri: String, modifier: Modifier = Modifier) {
    val qrMatrix = remember(upiUri) { encodeUpiQrMatrix(upiUri) }
    Surface(
        modifier = modifier
            .size(180.dp)
            .border(2.dp, BrandAccent, RoundedCornerShape(12.dp))
            .padding(8.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White
    ) {
        if (qrMatrix == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "QR unavailable.\nUse Pay via UPI App below.",
                    fontSize = 11.sp,
                    color = Color.DarkGray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val matrixWidth = qrMatrix.width.coerceAtLeast(1)
                val matrixHeight = qrMatrix.height.coerceAtLeast(1)
                val cellWidth = size.width / matrixWidth
                val cellHeight = size.height / matrixHeight
                for (y in 0 until matrixHeight) {
                    for (x in 0 until matrixWidth) {
                        if (qrMatrix.get(x, y)) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * cellWidth, y * cellHeight),
                                size = Size(cellWidth + 0.5f, cellHeight + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeesScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    com.sparkingpathshala.app.security.SensitiveAccessibilityGuard()
    val fees by viewModel.fees.collectAsState()
    val currentUser by viewModel.user.collectAsState()
    val upiConfig by viewModel.institutionUpiConfig.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val currentMonthName = remember {
        val cal = java.util.Calendar.getInstance()
        cal.getDisplayName(java.util.Calendar.MONTH, java.util.Calendar.LONG, java.util.Locale.US) ?: "January"
    }
    var selectedStudentMonth by remember { mutableStateOf(currentMonthName) }
    var logsTab by remember { mutableStateOf("receipts") }
    var proofsList by remember { mutableStateOf<List<TransactionResponse>>(emptyList()) }
    var isLoadingProofs by remember { mutableStateOf(false) }
    
    var showUtrDialog by remember { mutableStateOf(false) }
    var selectedFeeForReceipt by remember { mutableStateOf<FeeEntity?>(null) }

    fun refreshData() {
        viewModel.syncAll(forceRefresh = true)
        isLoadingProofs = true
        viewModel.getStudentTransactions { result ->
            isLoadingProofs = false
            result.onSuccess { list ->
                proofsList = list
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshData()
    }

    val allMonths = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    // Ensure valid selected month
    if (!allMonths.contains(selectedStudentMonth)) {
        selectedStudentMonth = "January"
    }

    val standardMonthlyFee = remember(fees) {
        fees.firstOrNull { it.amount > 0 }?.amount ?: 0.0
    }

    // Build the full 12-month grid ledger just like the web portal
    val fullMonthlyLedger = remember(fees, standardMonthlyFee) {
        allMonths.map { monthName ->
            val monthRecs = fees.filter { it.month.lowercase() == monthName.lowercase() }
            if (monthRecs.isEmpty()) {
                FeeEntity(
                    id = "default_${monthName.lowercase()}",
                    title = "$monthName School Fee",
                    amount = standardMonthlyFee,
                    dueDate = "N/A",
                    isPaid = false,
                    paidDate = "N/A",
                    receiptUrl = "",
                    status = "Unpaid",
                    month = monthName,
                    amountPaid = 0.0,
                    adjustedAmount = 0.0,
                    remarks = "N/A",
                    paymentMode = "N/A"
                )
            } else {
                val totalPaid = monthRecs.sumOf { it.amountPaid }
                val totalAdjusted = monthRecs.sumOf { it.adjustedAmount }
                val latestRec = monthRecs.last()
                val totalDue = if (latestRec.amount > 0) latestRec.amount else standardMonthlyFee
                val outstanding = maxOf(0.0, totalDue - totalPaid - totalAdjusted)
                
                val finalStatus = when {
                    outstanding == 0.0 && (totalPaid > 0.0 || totalAdjusted > 0.0) -> {
                        if (totalAdjusted >= totalDue) "Adjusted / Waiver" else "Paid"
                    }
                    totalPaid > 0.0 && outstanding > 0.0 -> "Partially Paid"
                    else -> "Unpaid"
                }

                val latestPaymentRec = monthRecs.reversed().firstOrNull { it.paidDate != "N/A" && it.paidDate.isNotEmpty() }
                val paymentDate = latestPaymentRec?.paidDate ?: "N/A"
                val remarksString = monthRecs.map { it.remarks }.filter { it != "N/A" && it.isNotEmpty() }.joinToString(", ").ifEmpty { "N/A" }

                FeeEntity(
                    id = latestRec.id,
                    title = latestRec.title,
                    amount = totalDue,
                    dueDate = latestRec.dueDate,
                    isPaid = finalStatus == "Paid",
                    paidDate = paymentDate,
                    receiptUrl = latestRec.receiptUrl,
                    status = finalStatus,
                    month = monthName,
                    amountPaid = totalPaid,
                    adjustedAmount = totalAdjusted,
                    remarks = remarksString,
                    paymentMode = latestRec.paymentMode
                )
            }
        }
    }

    val selectedMonthData = fullMonthlyLedger.find { it.month == selectedStudentMonth } ?: FeeEntity(
        id = "selected_default",
        title = "$selectedStudentMonth School Fee",
        amount = standardMonthlyFee,
        dueDate = "N/A",
        isPaid = false,
        paidDate = "N/A",
        receiptUrl = "",
        status = "Unpaid",
        month = selectedStudentMonth,
        amountPaid = 0.0,
        adjustedAmount = 0.0,
        remarks = "N/A",
        paymentMode = "N/A"
    )

    // Carry-over outstanding calculations matching the portal
    val carryOverDues = remember(fullMonthlyLedger, selectedStudentMonth) {
        val targetIndex = allMonths.indexOf(selectedStudentMonth)
        var carry = 0.0
        for (idx in 0 until targetIndex) {
            val mData = fullMonthlyLedger[idx]
            if (mData.amountPaid > 0.0 || mData.adjustedAmount > 0.0) {
                val monthOutstanding = mData.amount - mData.amountPaid - mData.adjustedAmount
                carry += maxOf(0.0, monthOutstanding)
            }
        }
        carry
    }

    val selectedMonthOutstanding = maxOf(0.0, selectedMonthData.amount - selectedMonthData.amountPaid - selectedMonthData.adjustedAmount)
    val totalOutstanding = carryOverDues + selectedMonthOutstanding
    val shouldShowScanner = selectedMonthData.status != "Paid" && selectedMonthData.status != "Adjusted / Waiver" && totalOutstanding > 0.0

    val configuredVpa = upiConfig.upiVpa.trim()
    val configuredPayee = upiConfig.payeeName.ifBlank { "Sparking Pathshala" }
    val upiUri = if (configuredVpa.isNotBlank()) {
        "upi://pay?pa=${Uri.encode(configuredVpa)}&pn=${Uri.encode(configuredPayee)}&am=${String.format(java.util.Locale.US, "%.2f", totalOutstanding)}&cu=INR&tn=${Uri.encode("$selectedStudentMonth tuition payment")}"
    } else {
        null
    }

    var pendingCsvContent by remember { mutableStateOf<String?>(null) }
    val csvCreateDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        val content = pendingCsvContent
        pendingCsvContent = null
        if (uri != null && content != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Unable to open destination file")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Fees history CSV exported successfully.", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "CSV export failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = "Fee Portal & Ledger",
                onNavigationClick = onBack,
                actions = {
                    if (fees.isNotEmpty()) {
                        IconButton(onClick = {
                            val csv = StringBuilder()
                            csv.append("Month,Total Due,Amount Paid,Waived,Status,Payment Mode,Date,UTR Ref\n")
                            fullMonthlyLedger.forEach { f ->
                                val cells = listOf(
                                    SecurityUtils.escapeCsvCell(f.month),
                                    SecurityUtils.escapeCsvCell(f.amount.toString()),
                                    SecurityUtils.escapeCsvCell(f.amountPaid.toString()),
                                    SecurityUtils.escapeCsvCell(f.adjustedAmount.toString()),
                                    SecurityUtils.escapeCsvCell(f.status),
                                    SecurityUtils.escapeCsvCell(f.paymentMode),
                                    SecurityUtils.escapeCsvCell(f.paidDate),
                                    SecurityUtils.escapeCsvCell(f.receiptUrl)
                                )
                                csv.append(cells.joinToString(",")).append("\n")
                            }
                            pendingCsvContent = csv.toString()
                            val safeStudentName = SecurityUtils.sanitizeFileName(currentUser?.name ?: "Student")
                            csvCreateDocumentLauncher.launch("SparkingPathshala_FeesHistory_${safeStudentName}.csv")
                        }) {
                            Icon(Icons.Default.Download, contentDescription = "Export CSV", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        var receiptsLimit by remember { mutableIntStateOf(10) }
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Section Title: Tuition Grid Ledger
                item {
                    Text(
                        text = "Tuition Grid Ledger",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandPrimary
                    )
                }

                // 12-Month Grid: Render in 3 columns
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (row in 0 until 4) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (col in 0 until 3) {
                                    val idx = row * 3 + col
                                    if (idx < fullMonthlyLedger.size) {
                                        val m = fullMonthlyLedger[idx]
                                        val isSelected = m.month == selectedStudentMonth
                                        val isUnbilled = m.amount <= 0.0 && m.amountPaid <= 0.0 && m.adjustedAmount <= 0.0 &&
                                            !m.status.equals("paid", ignoreCase = true) &&
                                            !m.status.equals("partially paid", ignoreCase = true) &&
                                            !m.status.equals("adjusted / waiver", ignoreCase = true) &&
                                            !m.status.equals("waiver", ignoreCase = true)
                                        val statusColors = getStatusColors(m.status)
                                        val tileBg = if (isUnbilled) MaterialTheme.colorScheme.surfaceVariant else statusColors.bg
                                        val tileBorder = if (isUnbilled) MaterialTheme.colorScheme.outlineVariant else statusColors.border
                                        val tileText = if (isUnbilled) MaterialTheme.colorScheme.onSurfaceVariant else statusColors.text

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(tileBg)
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) BrandAccent else tileBorder,
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .clickable { selectedStudentMonth = m.month }
                                                .padding(horizontal = 4.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = m.month.take(3).uppercase(),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp,
                                                    color = tileText
                                                )
                                                
                                                when {
                                                    m.status.equals("paid", ignoreCase = true) -> {
                                                        Text("Paid", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tileText)
                                                        Text("₹${m.amountPaid.toInt()}", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = tileText)
                                                    }
                                                    m.status.equals("partially paid", ignoreCase = true) -> {
                                                        Text("Partial", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tileText)
                                                        Text("Due: ₹${(m.amount - m.amountPaid - m.adjustedAmount).toInt()}", fontSize = 10.sp, color = tileText)
                                                    }
                                                    m.status.equals("adjusted / waiver", ignoreCase = true) || m.status.equals("waiver", ignoreCase = true) -> {
                                                        Text("Waived", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tileText)
                                                        Text("₹${m.adjustedAmount.toInt()}", fontSize = 10.sp, color = tileText)
                                                    }
                                                    isUnbilled -> {
                                                        Text("No Record", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = tileText)
                                                        Text("—", fontSize = 10.sp, color = tileText)
                                                    }
                                                    else -> {
                                                        Text("Due", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tileText)
                                                        Text("₹${m.amount.toInt()}", fontSize = 10.sp, color = tileText)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Month Details Card
                item {
                    val statusColors = getStatusColors(selectedMonthData.status)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${selectedMonthData.month} Ledger Dues",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = statusColors.bg,
                                    border = BorderStroke(1.dp, statusColors.border)
                                ) {
                                    Text(
                                        text = selectedMonthData.status.uppercase(),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColors.text,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = Color.LightGray.copy(alpha = 0.3f))

                            // Grid of Details
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Amount Paid", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("₹${selectedMonthData.amountPaid}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = semanticSurfaceColors(SemanticTone.SUCCESS).content)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Current Month Due", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("₹${selectedMonthData.amount}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (selectedMonthOutstanding > 0) StatusError else MaterialTheme.colorScheme.onSurface)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Concession / Waiver", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("₹${selectedMonthData.adjustedAmount}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = semanticSurfaceColors(SemanticTone.INFO).content)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Payment Mode", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(selectedMonthData.paymentMode, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Payment Date", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(selectedMonthData.paidDate, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Txn Reference No", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(selectedMonthData.receiptUrl.ifEmpty { "N/A" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = BrandPrimary)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Carry-over Balance", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("₹$carryOverDues", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (carryOverDues > 0) StatusError else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Total Outstanding Dues", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("₹$totalOutstanding", fontSize = 15.sp, fontWeight = FontWeight.Black, color = if (totalOutstanding > 0) StatusError else Color(0xFF2E7D32))
                                    }
                                }
                            }

                            // Waiver Remarks
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Text("Waiver Remarks / Admin Notes", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(selectedMonthData.remarks, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // UPI Payment QR code card
                if (shouldShowScanner) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, BrandPrimary),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Instant UPI Tuition Payment",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = BrandPrimary
                                )

                                Text(
                                    text = if (upiUri != null) {
                                        "Scan the QR using Google Pay, PhonePe, Paytm, or BHIM to pay total outstanding dues: ₹$totalOutstanding"
                                    } else {
                                        "Direct institutional UPI VPA is not yet configured on server for automatic QR generation. Pay total due (₹$totalOutstanding) at the coaching desk or official portal and submit your 12-digit UTR below."
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )

                                if (upiUri != null) {
                                    UpiQrCode(upiUri = upiUri)

                                    AppPrimaryButton(
                                        onClick = {
                                            try {
                                                val upiIntent = Intent(Intent.ACTION_VIEW, upiUri.toUri()).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(Intent.createChooser(upiIntent, "Pay Tuition Fee via UPI"))
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "No UPI app (GPay/PhonePe/Paytm) found on device.", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        containerColor = BrandAccent,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Payment, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Pay via UPI App (GPay / PhonePe / Paytm)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }

                                AppOutlinedButton(
                                    onClick = { showUtrDialog = true },
                                    strokeColor = BrandPrimary,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Submit UTR & Verify", color = BrandPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    item {
                        val successColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = successColors.container),
                            border = BorderStroke(1.dp, successColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = successColors.content)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Dues Cleared for $selectedStudentMonth! All tuition fee installments are settled.",
                                    color = successColors.content,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Logs & Receipts tab layout
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Logs & Receipts",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandPrimary
                        )

                        PrimaryTabRow(
                            selectedTabIndex = if (logsTab == "receipts") 0 else 1,
                            modifier = Modifier
                                .width(180.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, Color.LightGray.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                            indicator = {},
                            divider = {}
                        ) {
                            Tab(
                                selected = logsTab == "receipts",
                                onClick = { logsTab = "receipts" },
                                text = { Text("Receipts", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.background(if (logsTab == "receipts") BrandPrimary else Color.Transparent),
                                selectedContentColor = Color.White,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Tab(
                                selected = logsTab == "proofs",
                                onClick = { logsTab = "proofs" },
                                text = { Text("Proofs (${proofsList.count { it.status.lowercase() == "pending approval" || it.status.lowercase() == "rejected" }})", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.background(if (logsTab == "proofs") BrandPrimary else Color.Transparent),
                                selectedContentColor = Color.White,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (logsTab == "receipts") {
                    val officialReceipts = fullMonthlyLedger.filter {
                        it.amountPaid > 0.0 || it.adjustedAmount > 0.0
                    }.sortedByDescending { it.paidDate }

                    if (officialReceipts.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No official ledger receipts found yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    } else {
                        items(officialReceipts.take(receiptsLimit), key = { it.id }, contentType = { "fee" }) { rec ->
                            val rem = maxOf(0.0, rec.amount - rec.amountPaid - rec.adjustedAmount)
                            val statusColors = getStatusColors(rec.status)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${rec.month} Installment", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = statusColors.bg,
                                            border = BorderStroke(1.dp, statusColors.border)
                                        ) {
                                            Text(
                                                text = rec.status.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = statusColors.text,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Paid", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("₹${rec.amountPaid}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = semanticSurfaceColors(SemanticTone.SUCCESS).content)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Waived", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("₹${rec.adjustedAmount}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = semanticSurfaceColors(SemanticTone.INFO).content)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Remaining Due", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("₹$rem", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (rem > 0) StatusError else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Ref: ${rec.receiptUrl.ifEmpty { "N/A" }}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("Date: ${rec.paidDate}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }

                                        if (rec.amountPaid > 0.0) {
                                            Button(
                                                onClick = { selectedFeeForReceipt = rec },
                                                colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                modifier = Modifier.height(28.dp),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text("Receipt", fontSize = 10.sp, color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (officialReceipts.size > receiptsLimit) {
                            item {
                                AppPrimaryButton(
                                    onClick = { receiptsLimit += 10 },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                ) {
                                    Text("Load More (${officialReceipts.size - receiptsLimit} remaining)")
                                }
                            }
                        }
                    }
                } else {
                    // Proofs tab
                    val submittedProofs = proofsList.filter { 
                        val s = it.status.lowercase()
                        s == "pending approval" || s == "rejected"
                    }

                    if (isLoadingProofs) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = BrandAccent)
                            }
                        }
                    } else if (submittedProofs.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No pending transaction proofs found.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    } else {
                        items(submittedProofs, key = { it.id }, contentType = { "proof" }) { tx ->
                            val statusColors = getStatusColors(tx.status)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Color.LightGray.copy(alpha = 0.3f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${tx.month} Payment Proof", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = statusColors.bg,
                                            border = BorderStroke(1.dp, statusColors.border)
                                        ) {
                                            Text(
                                                text = tx.status.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = statusColors.text,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Amount Submitted", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("₹${tx.amount}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("UTR Ref", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(tx.utrNumber ?: "N/A", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Date Submitted", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            val dateClean = tx.createdAt.substringBefore("T")
                                            Text(text = dateClean, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    val reason = tx.rejectionReason
                                    if (reason != null && reason.isNotEmpty() && reason != "N/A") {
                                        val errColors = semanticSurfaceColors(SemanticTone.ERROR)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(errColors.container, RoundedCornerShape(4.dp))
                                                .border(1.dp, errColors.border, RoundedCornerShape(4.dp))
                                                .padding(6.dp)
                                        ) {
                                            Text(text = "Rejection Reason: $reason", color = errColors.content, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Receipt Dialog
            val rec = selectedFeeForReceipt
            if (rec != null) {
                ReceiptOverviewDialog(
                    fee = rec,
                    studentEmail = currentUser?.email ?: "student@sparkingpathshala.in",
                    onDismiss = { selectedFeeForReceipt = null }
                )
            }

            // UTR Submit Dialog
            if (showUtrDialog) {
                var utrNumber by remember { mutableStateOf("") }
                var isProcessing by remember { mutableStateOf(false) }
                var errorMessage by remember { mutableStateOf<String?>(null) }

                AlertDialog(
                    onDismissRequest = { if (!isProcessing) showUtrDialog = false },
                    title = { Text("Submit UPI UTR", fontWeight = FontWeight.Bold, color = BrandPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Enter the 12-digit transaction UTR reference number from your payment app.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = utrNumber,
                                onValueChange = { input -> 
                                    if (input.length <= 12 && input.all { it.isDigit() }) {
                                        utrNumber = input
                                    }
                                },
                                label = { Text("12-Digit UPI UTR No.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                isError = errorMessage != null,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (errorMessage != null) {
                                Text(errorMessage ?: "", color = StatusError, fontSize = 11.sp)
                            }
                        }
                    },
                    confirmButton = {
                        if (isProcessing) {
                            CircularProgressIndicator(color = BrandAccent, modifier = Modifier.size(24.dp))
                        } else {
                            AppPrimaryButton(
                                onClick = {
                                    if (isProcessing) return@AppPrimaryButton
                                    if (utrNumber.length != 12) {
                                        errorMessage = "UTR number must be exactly 12 digits."
                                        return@AppPrimaryButton
                                    }
                                    errorMessage = null
                                    isProcessing = true

                                    // Initialize Payment Session for outstanding dues on current month
                                    viewModel.initializePayment(selectedStudentMonth, totalOutstanding) { initRes ->
                                        initRes.onSuccess { txnRefId ->
                                            viewModel.verifyPayment(txnRefId, utrNumber) { verifyRes ->
                                                isProcessing = false
                                                verifyRes.onSuccess {
                                                    Toast.makeText(context, "Payment reference submitted successfully!", Toast.LENGTH_LONG).show()
                                                    refreshData()
                                                    showUtrDialog = false
                                                }.onFailure { err ->
                                                    errorMessage = err.localizedMessage ?: "Verification submission failed."
                                                }
                                            }
                                        }.onFailure { err ->
                                            isProcessing = false
                                            errorMessage = err.localizedMessage ?: "Session initialization failed."
                                        }
                                    }
                                },
                                enabled = !isProcessing,
                                containerColor = BrandPrimary,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text("Submit Verification", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    dismissButton = {
                        if (!isProcessing) {
                            TextButton(onClick = { showUtrDialog = false }) {
                                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ReceiptOverviewDialog(
    fee: FeeEntity,
    studentEmail: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val receiptId = remember(fee) { "REC-${fee.id.uppercase()}-${System.currentTimeMillis().toString().takeLast(6)}" }

    val receiptText = remember(fee, studentEmail, receiptId) {
        """
        =========================================
                  SPARKING PATHSHALA
               TUITION PAYMENT RECEIPT
        =========================================
        Receipt No: $receiptId
        Date: ${fee.paidDate}
        Status: PAID & VERIFIED
        
        Student Email: $studentEmail
        Fee Details: ${fee.title}
        Amount Paid: ₹${fee.amountPaid}
        Payment Mode: ${fee.paymentMode}
        Transaction Ref / UTR: ${fee.receiptUrl}
        
        Thank you for your payment!
        =========================================
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Receipt, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Tuition Fee Receipt", fontWeight = FontWeight.Bold, color = BrandPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "SPARKING PATHSHALA",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = BrandPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "INVOICE SUMMARY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = "-----------------------------------------", color = MaterialTheme.colorScheme.outlineVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Receipt No:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(receiptId, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Payment Date:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fee.paidDate, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Fee For:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fee.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Amount Paid:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("₹${fee.amountPaid}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusSuccess)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Ref/UTR ID:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fee.receiptUrl, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(text = "-----------------------------------------", color = MaterialTheme.colorScheme.outlineVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))

                val paidColors = semanticSurfaceColors(SemanticTone.SUCCESS)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(paidColors.container, RoundedCornerShape(8.dp))
                        .border(1.dp, paidColors.border, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("PAID & VERIFIED", color = paidColors.content, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Sparking Pathshala Fee Receipt")
                            putExtra(Intent.EXTRA_TEXT, receiptText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Receipt via"))
                    },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = BrandPrimary)
                }

                AppPrimaryButton(
                    onClick = {
                        coroutineScope.launch(Dispatchers.IO) {
                            try {
                                val exportsDir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
                                val safeTitle = SecurityUtils.sanitizeFileName(fee.title)
                                val file = java.io.File(exportsDir, "Sparking_Receipt_${safeTitle}.txt")
                                java.io.FileOutputStream(file).use { out ->
                                    out.write(receiptText.toByteArray(Charsets.UTF_8))
                                }
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                withContext(Dispatchers.Main) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Sparking Pathshala Fee Receipt")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    val chooser = Intent.createChooser(shareIntent, "Save or Share Receipt").apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(chooser)
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Export failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
