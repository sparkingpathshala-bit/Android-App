package com.sparkingpathshala.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.R
import com.sparkingpathshala.app.ui.theme.*

@Composable
fun LoginScreen(
    viewModel: AuthViewModel,
    onNavigateToSignup: () -> Unit,
    onLoginSuccess: () -> Unit
) {
    com.sparkingpathshala.app.security.SensitiveAccessibilityGuard()
    val uiState by viewModel.uiState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var showAdmissionFormDialog by remember { mutableStateOf(false) }
    var showAiCourseFormDialog by remember { mutableStateOf(false) }
    var forgotEmail by rememberSaveable { mutableStateOf("") }
    var forgotSending by remember { mutableStateOf(false) }
    var forgotFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    if (showAdmissionFormDialog) {
        AdmissionRegistrationDialog(
            viewModel = viewModel,
            onDismiss = { showAdmissionFormDialog = false }
        )
    }

    if (showAiCourseFormDialog) {
        FreeAiCourseDialog(
            viewModel = viewModel,
            onDismiss = { showAiCourseFormDialog = false }
        )
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!forgotSending) showForgotPasswordDialog = false
            },
            title = {
                Text(
                    text = "Reset Password",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your registered email address and we will send password reset instructions.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AppTextField(
                        value = forgotEmail,
                        onValueChange = {
                            forgotEmail = it
                            forgotFeedback = null
                        },
                        placeholderText = "Registered Email",
                        leadingIcon = Icons.Default.Email,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    forgotFeedback?.let { (isSuccess, msg) ->
                        val tone = semanticSurfaceColors(if (isSuccess) SemanticTone.SUCCESS else SemanticTone.ERROR)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tone.container,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                color = tone.content,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        forgotSending = true
                        forgotFeedback = null
                        viewModel.forgotPassword(forgotEmail) { res ->
                            forgotSending = false
                            res.onSuccess { msg ->
                                forgotFeedback = true to msg
                            }.onFailure { err ->
                                forgotFeedback = false to (err.localizedMessage ?: "Unable to request reset.")
                            }
                        }
                    },
                    enabled = !forgotSending && forgotEmail.isNotBlank()
                ) {
                    Text(if (forgotSending) "Sending..." else "Send Reset Link")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    enabled = !forgotSending
                ) {
                    Text("Close")
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.resetAuthState()
    }

    LaunchedEffect(uiState) {
        if (uiState is AuthUiState.Success) {
            onLoginSuccess()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AppScreenBackground()
        
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AppCard(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .wrapContentHeight(),
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // App Logo in clean ivory squircle
                    Surface(
                        modifier = Modifier.size(80.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFFFFBF5)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            Image(
                                painter = painterResource(id = R.drawable.brand_logo),
                                contentDescription = "Sparking Pathshala Logo",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "Sparking Pathshala",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 0.2.sp,
                        textAlign = TextAlign.Center
                    )
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    Text(
                        text = "Igniting Minds, Empowering Future",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    AppTextField(
                        value = email,
                        onValueChange = { 
                            email = it 
                            if (uiState is AuthUiState.Error) viewModel.clearError()
                        },
                        placeholderText = "Email or Mobile Number",
                        leadingIcon = Icons.Default.Email,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    AppTextField(
                        value = password,
                        onValueChange = { 
                            password = it 
                            if (uiState is AuthUiState.Error) viewModel.clearError()
                        },
                        placeholderText = "Password",
                        leadingIcon = Icons.Default.Lock,
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (email.trim().isNotBlank() && password.trim().isNotBlank()) {
                                    viewModel.login(email.trim(), password.trim())
                                }
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            text = "Forgot Password?",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable {
                                    forgotEmail = email.trim()
                                    forgotFeedback = null
                                    showForgotPasswordDialog = true
                                }
                                .padding(vertical = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (uiState is AuthUiState.Error) {
                        val errMsg = (uiState as AuthUiState.Error).message
                        val needsEmailVerification = errMsg.contains("verify", ignoreCase = true) ||
                            errMsg.contains("verification", ignoreCase = true)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = errMsg,
                                color = StatusError,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            if (needsEmailVerification && email.trim().contains("@")) {
                                var isResendingLogin by remember { mutableStateOf(false) }
                                TextButton(
                                    enabled = !isResendingLogin,
                                    onClick = {
                                        isResendingLogin = true
                                        viewModel.resendSignupVerification(email.trim()) { res ->
                                            isResendingLogin = false
                                            val toastText = res.getOrElse {
                                                it.localizedMessage ?: "Could not resend verification email."
                                            }
                                            android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                ) {
                                    Text(
                                        text = if (isResendingLogin) "Sending verification email..." else "Resend Verification Email",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState is AuthUiState.Loading) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else {
                        AppPrimaryButton(
                            onClick = { viewModel.login(email.trim(), password.trim()) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = "LOG IN",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.clickable { onNavigateToSignup() },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Don't have an account? ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        Text(
                            text = "SIGN UP",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            style = TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Guest Mode Bypass
                    AppOutlinedButton(
                        onClick = { viewModel.loginAsGuest() },
                        strokeColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Explore App as Guest",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "QUICK FORMS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val primaryTone = semanticSurfaceColors(SemanticTone.PRIMARY)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdmissionFormDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        color = primaryTone.container,
                        border = androidx.compose.foundation.BorderStroke(1.dp, primaryTone.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, tint = primaryTone.content, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Registration Form for Admission",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Apply for Classes 1–12 & JEE/NEET Foundation",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = primaryTone.content)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val successTone = semanticSurfaceColors(SemanticTone.SUCCESS)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAiCourseFormDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        color = successTone.container,
                        border = androidx.compose.foundation.BorderStroke(1.dp, successTone.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = successTone.content, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Free Weekly AI Course (Class 8+)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "FREE • 1 hour/week • Apply for seat approval",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = successTone.content)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "All rights reserved Sparking Pathshala 2027.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
fun SignupScreen(
    viewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit,
    onSignupSuccess: () -> Unit,
    onGuestLoginSuccess: () -> Unit = {}
) {
    com.sparkingpathshala.app.security.SensitiveAccessibilityGuard()
    val uiState by viewModel.uiState.collectAsState()
    val pendingSignupMessage by viewModel.pendingSignupMessage.collectAsState()
    var isResendingVerification by remember { mutableStateOf(false) }

    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var parentsMobile by rememberSaveable { mutableStateOf("") }
    var isUnder18 by rememberSaveable { mutableStateOf(true) }
    var classLevel by rememberSaveable { mutableStateOf("Class 10") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var consentChecked by rememberSaveable { mutableStateOf(false) }
    var isGuestLoginAttempt by remember { mutableStateOf(false) }
    
    var showLegalModal by remember { mutableStateOf(false) }
    var legalModalTab by remember { mutableIntStateOf(0) }

    var expandedClassMenu by remember { mutableStateOf(false) }
    val classes = remember { (1..12).map { "Class $it" } + listOf("JEE/NEET Prep", "Government Exams") }

    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.resetAuthState()
    }

    LaunchedEffect(uiState) {
        when (uiState) {
            is AuthUiState.Success -> {
                if (isGuestLoginAttempt) {
                    onGuestLoginSuccess()
                } else {
                    onSignupSuccess()
                }
            }
            is AuthUiState.PendingApproval -> {
                android.widget.Toast.makeText(context, "Check your email to verify your account!", android.widget.Toast.LENGTH_LONG).show()
            }
            is AuthUiState.Error -> {
                val errorMsg = (uiState as AuthUiState.Error).message
                android.widget.Toast.makeText(context, errorMsg, android.widget.Toast.LENGTH_LONG).show()
            }
            else -> {}
        }
    }

    if (showLegalModal) {
        LegalTermsDialog(
            initialTab = legalModalTab,
            onDismiss = { showLegalModal = false }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AppScreenBackground()
        
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AppCard(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .wrapContentHeight(),
                cornerRadius = 24.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // App Logo in Squircle Card
                    Surface(
                        modifier = Modifier.size(76.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        border = androidx.compose.foundation.BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.18f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            Image(
                                painter = painterResource(id = R.drawable.brand_logo),
                                contentDescription = "Sparking Pathshala Logo",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Create Account",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 0.2.sp,
                        textAlign = TextAlign.Center
                    )
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    Text(
                        text = "Join Sparking Pathshala's Digital Portal",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    AppTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholderText = "Full Name",
                        leadingIcon = Icons.Default.Person,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppTextField(
                        value = email,
                        onValueChange = { email = it },
                        placeholderText = "Email Address",
                        leadingIcon = Icons.Default.Email,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    AppTextField(
                        value = mobile,
                        onValueChange = { mobile = it },
                        placeholderText = "Mobile Number",
                        leadingIcon = Icons.Default.Phone,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(modifier = Modifier.fillMaxWidth()) {
                        val dropdownBg = MaterialTheme.colorScheme.surfaceVariant
                        val dropdownBorder = MaterialTheme.colorScheme.outline
                        val textColor = MaterialTheme.colorScheme.onSurface

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .background(dropdownBg, RoundedCornerShape(14.dp))
                                .border(1.dp, dropdownBorder, RoundedCornerShape(14.dp))
                                .clickable { expandedClassMenu = true }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Class,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp).padding(end = 4.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = classLevel,
                                    color = textColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        
                        DropdownMenu(
                            expanded = expandedClassMenu,
                            onDismissRequest = { expandedClassMenu = false },
                            modifier = Modifier.fillMaxWidth(0.8f)
                        ) {
                            classes.forEach { selectedClass ->
                                DropdownMenuItem(
                                    text = { Text(selectedClass, fontWeight = FontWeight.Medium) },
                                    onClick = {
                                        classLevel = selectedClass
                                        expandedClassMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // DPDP Act Age Gate & Parent/Guardian Mobile Contact (matches live website direct consent flow)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Student is under 18 (Classes 1–12)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isUnder18) "Parent/guardian mobile required (DPDP Act)" else "Self-consent (18+)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isUnder18,
                            onCheckedChange = { isUnder18 = it }
                        )
                    }

                    if (isUnder18) {
                        Spacer(modifier = Modifier.height(10.dp))

                        AppTextField(
                            value = parentsMobile,
                            onValueChange = {
                                parentsMobile = it.filter { ch -> ch.isDigit() }.take(10)
                            },
                            placeholderText = "Parent / Guardian Mobile (10 digits)",
                            leadingIcon = Icons.Default.Phone,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    AppTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholderText = "Password",
                        leadingIcon = Icons.Default.Lock,
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    AppTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        placeholderText = "Confirm Password",
                        leadingIcon = Icons.Default.Lock,
                        trailingIcon = {
                            IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                Icon(
                                    imageVector = if (confirmPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (confirmPasswordVisible) "Hide password" else "Show password",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val trimmedPwd = password.trim()
                    val trimmedConfirm = confirmPassword.trim()
                    val hasMinLen = trimmedPwd.length >= 8
                    val hasLetterAndNum = trimmedPwd.any { it.isLetter() } && trimmedPwd.any { it.isDigit() }
                    val passwordsMatch = trimmedPwd.isNotEmpty() && trimmedPwd == trimmedConfirm
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        PasswordRuleHint("At least 8 characters", hasMinLen)
                        PasswordRuleHint("Includes at least 1 letter and 1 number", hasLetterAndNum)
                        if (confirmPassword.isNotEmpty()) {
                            PasswordRuleHint("Passwords match", passwordsMatch)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (uiState is AuthUiState.Error) {
                        val errMsg = (uiState as AuthUiState.Error).message
                        val needsEmailVerification = errMsg.contains("verify", ignoreCase = true) ||
                            errMsg.contains("verification", ignoreCase = true)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = errMsg,
                                color = StatusError,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            if (needsEmailVerification && email.trim().contains("@")) {
                                var isResendingLogin by remember { mutableStateOf(false) }
                                TextButton(
                                    enabled = !isResendingLogin,
                                    onClick = {
                                        isResendingLogin = true
                                        viewModel.resendSignupVerification(email.trim()) { res ->
                                            isResendingLogin = false
                                            val toastText = res.getOrElse {
                                                it.localizedMessage ?: "Could not resend verification email."
                                            }
                                            android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                ) {
                                    Text(
                                        text = if (isResendingLogin) "Sending verification email..." else "Resend Verification Email",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    if (uiState is AuthUiState.PendingApproval) {
                        AlertDialog(
                            onDismissRequest = {
                                viewModel.clearError()
                                onNavigateToLogin()
                            },
                            title = { Text("Verify Your Email", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        pendingSignupMessage
                                            ?: "Your account has been created! We sent a verification link to ${email.trim().ifBlank { "your email" }}. Please verify your email (check inbox & spam) while awaiting admin approval.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        enabled = !isResendingVerification && email.isNotBlank(),
                                        onClick = {
                                            isResendingVerification = true
                                            viewModel.resendSignupVerification(email.trim()) { res ->
                                                isResendingVerification = false
                                                val toastText = res.getOrElse { it.localizedMessage ?: "Could not resend verification email." }
                                                android.widget.Toast.makeText(context, toastText, android.widget.Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(
                                            if (isResendingVerification) "Sending verification email..." else "Resend Verification Email",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        viewModel.clearError()
                                        onNavigateToLogin()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text("Go to Log In")
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = consentChecked,
                            onCheckedChange = { consentChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "I confirm that I am 18+ or registering with consent of my parent/guardian.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "I agree to the ",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Terms of Use",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        legalModalTab = 1
                                        showLegalModal = true
                                    }
                                )
                                Text(
                                    text = " & ",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Privacy Policy",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        legalModalTab = 0
                                        showLegalModal = true
                                    }
                                )
                            }
                            Text(
                                text = "Consent to data processing per sparkingpathshala.in",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable {
                                    legalModalTab = 2
                                    showLegalModal = true
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val isGuardianGateSatisfied = !isUnder18 || parentsMobile.length == 10

                    if (uiState is AuthUiState.Loading) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    } else {
                        AppPrimaryButton(
                            onClick = {
                                val cleanName = name.trim()
                                val cleanEmail = email.trim()
                                val cleanMobile = mobile.trim()
                                val cleanPassword = password.trim()
                                val cleanConfirm = confirmPassword.trim()
                                val cleanClass = classLevel.trim()
                                if (cleanName.isBlank() || cleanEmail.isBlank() || cleanMobile.isBlank() || cleanPassword.isBlank() || cleanConfirm.isBlank()) {
                                    android.widget.Toast.makeText(context, "Please fill in all fields", android.widget.Toast.LENGTH_SHORT).show()
                                    return@AppPrimaryButton
                                }
                                if (isUnder18 && parentsMobile.length != 10) {
                                    android.widget.Toast.makeText(context, "Please enter a valid 10-digit parent/guardian mobile number", android.widget.Toast.LENGTH_SHORT).show()
                                    return@AppPrimaryButton
                                }
                                val passwordError = AuthViewModel.validateSignupPassword(cleanPassword, cleanConfirm)
                                if (passwordError != null) {
                                    android.widget.Toast.makeText(context, passwordError, android.widget.Toast.LENGTH_LONG).show()
                                    return@AppPrimaryButton
                                }
                                viewModel.signup(
                                    name = cleanName,
                                    email = cleanEmail,
                                    classSelection = cleanClass,
                                    mobile = cleanMobile,
                                    password = cleanPassword,
                                    parentsMobile = if (isUnder18) parentsMobile.trim() else "N/A",
                                    isMinor = isUnder18,
                                    guardianConsentAccepted = consentChecked
                                )
                            },
                            enabled = consentChecked && isGuardianGateSatisfied,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = "SIGN UP",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (consentChecked && isGuardianGateSatisfied) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigateToLogin() },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Already have an account? ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        Text(
                            text = "LOG IN",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            style = TextStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Guest Mode Bypass
                    AppOutlinedButton(
                        onClick = {
                            isGuestLoginAttempt = true
                            viewModel.loginAsGuest()
                        },
                        strokeColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Explore App as Guest",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "All rights reserved Sparking Pathshala 2027.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PasswordRuleHint(label: String, satisfied: Boolean) {
    val color = if (satisfied) semanticSurfaceColors(SemanticTone.SUCCESS).content else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (satisfied) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = color
        )
    }
}
