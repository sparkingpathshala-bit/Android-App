package com.sparkingpathshala.app.ui.auth

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.viewinterop.AndroidView
import com.sparkingpathshala.app.ui.common.AppTopBar
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.sparkingpathshala.app.ui.common.AppStatusBadge
import com.sparkingpathshala.app.ui.theme.*
import java.util.Calendar
import java.util.Locale

private val ADMISSION_CLASS_OPTIONS = listOf(
    "Class 1", "Class 2", "Class 3", "Class 4", "Class 5", "Class 6",
    "Class 7", "Class 8", "Class 9", "Class 10",
    "Class 11 & 12, Arts",
    "Class 11 & 12, PCM",
    "Class 11 & 12, PCB",
    "Class 11 & 12, Commerce"
)

private val MARKSHEET_TYPE_OPTIONS = listOf("percent" to "Percentage (%)", "cgpa" to "CGPA")

private val AI_COURSE_CLASS_OPTIONS = listOf(
    "Class 8", "Class 9", "Class 10",
    "Class 11 & 12, PCM",
    "Class 11 & 12, PCB",
    "Class 11 & 12, Commerce",
    "Class 11 & 12, Arts",
    "College / Graduate"
)

private val AI_EXPERIENCE_OPTIONS = listOf(
    "Complete Beginner",
    "Some Exposure (ChatGPT / Scratch / Basics)",
    "Comfortable with Coding / AI Tools"
)

private val AI_SLOT_OPTIONS = listOf(
    "Sunday Morning (10:00 AM - 11:00 AM IST)",
    "Sunday Evening (5:00 PM - 6:00 PM IST)",
    "Saturday Evening (6:00 PM - 7:00 PM IST)",
    "Any Available Slot"
)

private const val MAX_PHOTO_BYTES = 200L * 1024L
private const val MAX_SIGNATURE_BYTES = 75L * 1024L
private const val WEB_ADMISSION_URL = "https://www.sparkingpathshala.in/register"
private const val WEB_AI_COURSE_URL = "https://www.sparkingpathshala.in/ai-course-register"

@Composable
fun AdmissionRegistrationDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var studentName by rememberSaveable { mutableStateOf("") }
    var dob by rememberSaveable { mutableStateOf("") }
    var fatherName by rememberSaveable { mutableStateOf("") }
    var motherName by rememberSaveable { mutableStateOf("") }
    var selectedClass by rememberSaveable { mutableStateOf("Class 10") }
    var schoolName by rememberSaveable { mutableStateOf("") }
    var permanentAddress by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var altMobile by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var marksheetType by rememberSaveable { mutableStateOf("percent") }
    var marksheetValue by rememberSaveable { mutableStateOf("") }
    var termsAccepted by rememberSaveable { mutableStateOf(false) }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var photoLabel by remember { mutableStateOf<String?>(null) }
    var signatureUri by remember { mutableStateOf<Uri?>(null) }
    var signatureLabel by remember { mutableStateOf<String?>(null) }

    var formToken by remember { mutableStateOf("") }
    var turnstileSiteKey by remember { mutableStateOf<String?>(null) }
    var metaLoading by remember { mutableStateOf(true) }

    var classExpanded by remember { mutableStateOf(false) }
    var marksheetExpanded by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var referenceCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.getAdmissionFormMeta { result ->
            metaLoading = false
            result.onSuccess { meta ->
                formToken = meta.formToken.orEmpty()
                turnstileSiteKey = meta.turnstileSiteKey?.takeIf { it.isNotBlank() }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val (name, size) = queryUriMeta(context, uri)
            if (size > MAX_PHOTO_BYTES) {
                errorMessage = "Passport photo must be 200 KB or smaller (selected: ${size / 1024} KB)."
            } else {
                photoUri = uri
                photoLabel = "$name (${(size / 1024).coerceAtLeast(1)} KB)"
                errorMessage = null
            }
        }
    }

    val signaturePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val (name, size) = queryUriMeta(context, uri)
            if (size > MAX_SIGNATURE_BYTES) {
                errorMessage = "Parent/Guardian signature must be 75 KB or smaller (selected: ${size / 1024} KB)."
            } else {
                signatureUri = uri
                signatureLabel = "$name (${(size / 1024).coerceAtLeast(1)} KB)"
                errorMessage = null
            }
        }
    }

    val openDobPicker = {
        val cal = Calendar.getInstance()
        cal.add(Calendar.YEAR, -14)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                dob = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                errorMessage = null
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    if (showLegalDialog) {
        LegalTermsDialog(initialTab = 0, onDismiss = { showLegalDialog = false })
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        if (!metaLoading && !turnstileSiteKey.isNullOrBlank() && referenceCode == null) {
            InAppFormWebViewDialogBody(
                title = "Registration Form for Admission",
                subtitle = "Verified in-app form • sparkingpathshala.in",
                url = WEB_ADMISSION_URL,
                onClose = onDismiss
            )
            return@Dialog
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 540.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FormHeader(
                    badge = "STUDENT ADMISSION FORM",
                    badgeTone = SemanticTone.PRIMARY,
                    title = "Registration Form for Admission",
                    subtitle = "Once approved by admin, your Login ID (email) & temporary password will be emailed.",
                    enabled = !isSubmitting,
                    onClose = onDismiss
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                if (referenceCode != null) {
                    FormSuccessContent(
                        title = "Form Submitted!",
                        referenceCode = referenceCode.orEmpty(),
                        message = "Your application has been received by the office. Once approved, your Registration ID, login ID (email), and temporary password will be sent to $email.",
                        subNote = "On first login, you will be asked to change your temporary password. Helpline: +91-8383967339",
                        onClose = onDismiss
                    )
                } else {
                    SectionLabel("Student Details")

                    AppTextField(
                        value = studentName,
                        onValueChange = { studentName = it; errorMessage = null },
                        placeholderText = "Student Name (as on school record) *",
                        leadingIcon = Icons.Default.Person,
                        modifier = Modifier.fillMaxWidth()
                    )

                    DobPickerField(dob = dob, onClick = openDobPicker)

                    AppTextField(
                        value = fatherName,
                        onValueChange = { fatherName = it; errorMessage = null },
                        placeholderText = "Father's Name *",
                        leadingIcon = Icons.Default.SupervisorAccount,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = motherName,
                        onValueChange = { motherName = it; errorMessage = null },
                        placeholderText = "Mother's Name *",
                        leadingIcon = Icons.Default.SupervisorAccount,
                        modifier = Modifier.fillMaxWidth()
                    )

                    DropdownSelectorField(
                        label = "Class *",
                        selectedValue = selectedClass,
                        options = ADMISSION_CLASS_OPTIONS,
                        expanded = classExpanded,
                        onExpandedChange = { classExpanded = it },
                        onSelect = { selectedClass = it; classExpanded = false }
                    )

                    AppTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it; errorMessage = null },
                        placeholderText = "School / College Name *",
                        leadingIcon = Icons.Default.School,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = permanentAddress,
                        onValueChange = { permanentAddress = it; errorMessage = null },
                        placeholderText = "Permanent Address (House, Area, City, PIN) *",
                        leadingIcon = Icons.Default.Home,
                        modifier = Modifier.fillMaxWidth()
                    )

                    SectionLabel("Contact & Previous Academic Score")

                    AppTextField(
                        value = mobile,
                        onValueChange = { mobile = it.filter(Char::isDigit).take(10); errorMessage = null },
                        placeholderText = "Contact Number (10 digits) *",
                        leadingIcon = Icons.Default.Phone,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = altMobile,
                        onValueChange = { altMobile = it.filter(Char::isDigit).take(10); errorMessage = null },
                        placeholderText = "Alt. Contact Number (Optional)",
                        leadingIcon = Icons.Default.Phone,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = email,
                        onValueChange = { email = it; errorMessage = null },
                        placeholderText = "Email Address (Login ID after approval) *",
                        leadingIcon = Icons.Default.Email,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            DropdownSelectorField(
                                label = "Marksheet Type",
                                selectedValue = MARKSHEET_TYPE_OPTIONS.firstOrNull { it.first == marksheetType }?.second ?: "Percentage (%)",
                                options = MARKSHEET_TYPE_OPTIONS.map { it.second },
                                expanded = marksheetExpanded,
                                onExpandedChange = { marksheetExpanded = it },
                                onSelect = { picked ->
                                    marksheetType = MARKSHEET_TYPE_OPTIONS.firstOrNull { it.second == picked }?.first ?: "percent"
                                    marksheetExpanded = false
                                }
                            )
                        }
                        AppTextField(
                            value = marksheetValue,
                            onValueChange = { marksheetValue = it; errorMessage = null },
                            placeholderText = if (marksheetType == "cgpa") "e.g. 9.2" else "e.g. 88.5",
                            leadingIcon = Icons.Default.Grade,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SectionLabel("Photo & Signature (JPG/PNG/WebP)")

                    FilePickerRow(
                        label = "Passport Photo (max 200 KB) *",
                        selectedLabel = photoLabel,
                        onPick = { photoPicker.launch("image/*") }
                    )

                    FilePickerRow(
                        label = "Parent / Guardian Signature (max 75 KB) *",
                        selectedLabel = signatureLabel,
                        onPick = { signaturePicker.launch("image/*") }
                    )

                    ConsentCheckboxRow(
                        checked = termsAccepted,
                        onCheckedChange = { termsAccepted = it; errorMessage = null },
                        text = "I am the parent/legal guardian (or 18+ student) and agree to the Terms & Conditions, Privacy Policy, and Data Consent.",
                        onViewPolicy = { showLegalDialog = true }
                    )

                    errorMessage?.let { FormErrorBanner(it) }

                    AppPrimaryButton(
                        onClick = {
                            if (photoUri == null || signatureUri == null) {
                                errorMessage = "Please upload both Passport Photo and Parent/Guardian Signature."
                                return@AppPrimaryButton
                            }
                            isSubmitting = true
                            errorMessage = null
                            viewModel.submitCoachingAdmissionFull(
                                context = context,
                                studentName = studentName,
                                dob = dob,
                                fatherName = fatherName,
                                motherName = motherName,
                                classSelection = selectedClass,
                                schoolName = schoolName,
                                permanentAddress = permanentAddress,
                                mobile = mobile,
                                altMobile = altMobile,
                                email = email,
                                marksheetType = marksheetType,
                                marksheetValue = marksheetValue,
                                termsAccepted = termsAccepted,
                                photoUri = photoUri,
                                signatureUri = signatureUri,
                                formToken = formToken
                            ) { result ->
                                isSubmitting = false
                                result.onSuccess { ref -> referenceCode = ref }
                                    .onFailure { err -> errorMessage = err.localizedMessage ?: "Submission failed." }
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submitting...")
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submit Admission Form", fontWeight = FontWeight.Bold)
                        }
                    }

                    TextButton(
                        onClick = { openInCustomTab(context, WEB_ADMISSION_URL) },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Open on sparkingpathshala.in/register", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun FreeAiCourseDialog(
    viewModel: AuthViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var studentName by rememberSaveable { mutableStateOf("") }
    var dob by rememberSaveable { mutableStateOf("") }
    var selectedClass by rememberSaveable { mutableStateOf("Class 9") }
    var schoolName by rememberSaveable { mutableStateOf("") }
    var parentName by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var experienceLevel by rememberSaveable { mutableStateOf(AI_EXPERIENCE_OPTIONS.first()) }
    var preferredSlot by rememberSaveable { mutableStateOf(AI_SLOT_OPTIONS.first()) }
    var termsAccepted by rememberSaveable { mutableStateOf(false) }

    var formToken by remember { mutableStateOf("") }
    var turnstileSiteKey by remember { mutableStateOf<String?>(null) }
    var metaLoading by remember { mutableStateOf(true) }

    var classExpanded by remember { mutableStateOf(false) }
    var expExpanded by remember { mutableStateOf(false) }
    var slotExpanded by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var referenceCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.getAdmissionFormMeta { result ->
            metaLoading = false
            result.onSuccess { meta ->
                formToken = meta.formToken.orEmpty()
                turnstileSiteKey = meta.turnstileSiteKey?.takeIf { it.isNotBlank() }
            }
        }
    }

    val openDobPicker = {
        val cal = Calendar.getInstance()
        cal.add(Calendar.YEAR, -14)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                dob = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                errorMessage = null
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    if (showLegalDialog) {
        LegalTermsDialog(initialTab = 2, onDismiss = { showLegalDialog = false })
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        if (!metaLoading && !turnstileSiteKey.isNullOrBlank() && referenceCode == null) {
            InAppFormWebViewDialogBody(
                title = "Free Weekly AI Course",
                subtitle = "Verified in-app form • Class 8+",
                url = WEB_AI_COURSE_URL,
                onClose = onDismiss
            )
            return@Dialog
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 540.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FormHeader(
                    badge = "FREE • 1 HR / WEEK",
                    badgeTone = SemanticTone.SUCCESS,
                    title = "Free Weekly AI Course (Class 8+)",
                    subtitle = "We send an email verification link. Once verified, your form is sent to the Admin Panel.",
                    enabled = !isSubmitting,
                    onClose = onDismiss
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                if (referenceCode != null) {
                    FormSuccessContent(
                        title = "Please Check Your Email!",
                        referenceCode = referenceCode.orEmpty(),
                        message = "We have sent a confirmation link to $email. Open that email (check Spam/Promotions if needed) and click the link to finish registration.",
                        subNote = "Only verified applications are forwarded to the Admin Panel for approval. Support: +91-8383967339",
                        onClose = onDismiss
                    )
                } else {
                    AppTextField(
                        value = studentName,
                        onValueChange = { studentName = it; errorMessage = null },
                        placeholderText = "Student Name *",
                        leadingIcon = Icons.Default.Person,
                        modifier = Modifier.fillMaxWidth()
                    )

                    DobPickerField(dob = dob, onClick = openDobPicker)

                    DropdownSelectorField(
                        label = "Current Class (Class 8 & above) *",
                        selectedValue = selectedClass,
                        options = AI_COURSE_CLASS_OPTIONS,
                        expanded = classExpanded,
                        onExpandedChange = { classExpanded = it },
                        onSelect = { selectedClass = it; classExpanded = false }
                    )

                    AppTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it; errorMessage = null },
                        placeholderText = "School / College Name *",
                        leadingIcon = Icons.Default.School,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = parentName,
                        onValueChange = { parentName = it; errorMessage = null },
                        placeholderText = "Parent / Guardian Name *",
                        leadingIcon = Icons.Default.SupervisorAccount,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AppTextField(
                        value = mobile,
                        onValueChange = { mobile = it.filter(Char::isDigit).take(10); errorMessage = null },
                        placeholderText = "Mobile / WhatsApp Number (10 digits) *",
                        leadingIcon = Icons.Default.Phone,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Up to 2 siblings can register with the same mobile number.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AppTextField(
                        value = email,
                        onValueChange = { email = it; errorMessage = null },
                        placeholderText = "Email Address (verification link sent here) *",
                        leadingIcon = Icons.Default.Email,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )

                    DropdownSelectorField(
                        label = "Prior AI / Computer Experience",
                        selectedValue = experienceLevel,
                        options = AI_EXPERIENCE_OPTIONS,
                        expanded = expExpanded,
                        onExpandedChange = { expExpanded = it },
                        onSelect = { experienceLevel = it; expExpanded = false }
                    )

                    DropdownSelectorField(
                        label = "Preferred Weekly Slot",
                        selectedValue = preferredSlot,
                        options = AI_SLOT_OPTIONS,
                        expanded = slotExpanded,
                        onExpandedChange = { slotExpanded = it },
                        onSelect = { preferredSlot = it; slotExpanded = false }
                    )

                    ConsentCheckboxRow(
                        checked = termsAccepted,
                        onCheckedChange = { termsAccepted = it; errorMessage = null },
                        text = "I am the parent/legal guardian (or 18+ student) and agree to the Privacy Policy and Data Consent (DPDP Act).",
                        onViewPolicy = { showLegalDialog = true }
                    )

                    errorMessage?.let { FormErrorBanner(it) }

                    AppPrimaryButton(
                        onClick = {
                            isSubmitting = true
                            errorMessage = null
                            viewModel.submitAiCourseFull(
                                studentName = studentName,
                                dob = dob,
                                classSelection = selectedClass,
                                schoolName = schoolName,
                                parentName = parentName,
                                mobile = mobile,
                                email = email,
                                experienceLevel = experienceLevel,
                                preferredSlot = preferredSlot,
                                termsAccepted = termsAccepted,
                                formToken = formToken
                            ) { result ->
                                isSubmitting = false
                                result.onSuccess { ref -> referenceCode = ref }
                                    .onFailure { err -> errorMessage = err.localizedMessage ?: "Submission failed." }
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sending Verification Link...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submit Registration", fontWeight = FontWeight.Bold)
                        }
                    }

                    TextButton(
                        onClick = { openInCustomTab(context, WEB_AI_COURSE_URL) },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text("Open on sparkingpathshala.in/ai-course-register", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun openInCustomTab(context: android.content.Context, url: String) {
    val uri = url.toUri()
    try {
        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(0xFF881337.toInt())
            .setNavigationBarColor(0xFF881337.toInt())
            .build()
        val customTabsIntent = CustomTabsIntent.Builder()
            .setDefaultColorSchemeParams(colorParams)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(false)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .build()
        customTabsIntent.launchUrl(context, uri)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            android.widget.Toast.makeText(
                context,
                "Unable to open browser. Please visit $url",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
}

private fun queryUriMeta(context: android.content.Context, uri: Uri): Pair<String, Long> {
    var name = "selected_file"
    var size = 0L
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) name = c.getString(nameIdx) ?: name
            if (sizeIdx >= 0) size = c.getLong(sizeIdx)
        }
    }
    return name to size
}

@Composable
private fun FormHeader(
    badge: String,
    badgeTone: SemanticTone,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AppStatusBadge(text = badge, tone = badgeTone)
            Spacer(modifier = Modifier.height(6.dp))
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
        }
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(Icons.Default.Close, contentDescription = "Close")
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun DobPickerField(dob: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Cake, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (dob.isBlank()) "Date of Birth *" else "DOB: $dob",
                    color = if (dob.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp
                )
            }
            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FilePickerRow(
    label: String,
    selectedLabel: String?,
    onPick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = selectedLabel ?: "Tap to choose image",
                    fontSize = 11.sp,
                    color = if (selectedLabel != null) semanticSurfaceColors(SemanticTone.SUCCESS).content else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.Default.UploadFile, contentDescription = "Upload", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun isAllowedFormHost(uri: Uri?): Boolean {
    val host = uri?.host?.lowercase(Locale.US) ?: return false
    return host == "sparkingpathshala.in" ||
        host.endsWith(".sparkingpathshala.in") ||
        host == "challenges.cloudflare.com" ||
        host.endsWith(".cloudflare.com")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppFormWebViewDialogBody(
    title: String,
    subtitle: String,
    url: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var loadingProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (uri != null) {
            callback?.onReceiveValue(arrayOf(uri))
        } else {
            callback?.onReceiveValue(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
        ) {
            AppTopBar(
                title = title,
                subtitle = subtitle,
                onNavigationClick = onClose,
                isDrawerMenu = false,
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload form")
                    }
                }
            )

            if (loadingProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadingProgress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url ?: return true
                                if (isAllowedFormHost(target)) {
                                    return false
                                }
                                openInCustomTab(context, target.toString())
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadingProgress = newProgress
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback
                                return try {
                                    fileChooserLauncher.launch("image/*")
                                    true
                                } catch (_: Exception) {
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = null
                                    false
                                }
                            }
                        }

                        loadUrl(url)
                        webViewRef = this
                    }
                }
            )
        }
    }
}

@Composable
private fun DropdownSelectorField(
    label: String,
    selectedValue: String,
    options: List<String>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit
) {
    Column {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandedChange(true) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        selectedValue,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = label)
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) }
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = opt,
                                color = if (opt == selectedValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (opt == selectedValue) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = { onSelect(opt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsentCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: String,
    onViewPolicy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Column(modifier = Modifier.padding(top = 10.dp)) {
            Text(text = text, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onViewPolicy != null) {
                Text(
                    text = "View Privacy Policy & Terms",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onViewPolicy() }
                        .padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun FormErrorBanner(message: String) {
    val err = semanticSurfaceColors(SemanticTone.ERROR)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = err.container,
        border = BorderStroke(1.dp, err.border)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = err.content, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(message, color = err.content, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun FormSuccessContent(
    title: String,
    referenceCode: String,
    message: String,
    subNote: String,
    onClose: () -> Unit
) {
    val ok = semanticSurfaceColors(SemanticTone.SUCCESS)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = RoundedCornerShape(18.dp),
            color = ok.container,
            border = BorderStroke(1.dp, ok.border)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ok.content, modifier = Modifier.size(34.dp))
            }
        }
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
        AppStatusBadge(text = "REF: $referenceCode", tone = SemanticTone.INFO)
        Text(message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, lineHeight = 18.sp)
        Text(subNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 17.sp)
        Spacer(modifier = Modifier.height(6.dp))
        AppPrimaryButton(text = "Done", onClick = onClose, modifier = Modifier.fillMaxWidth())
    }
}
