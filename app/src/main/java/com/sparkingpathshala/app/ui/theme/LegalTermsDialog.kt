package com.sparkingpathshala.app.ui.theme

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LegalTermsDialog(
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Sparking Pathshala Legal Terms",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Effective January 1, 2027 • sparkingpathshala.in",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Privacy", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Terms", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Data Consent", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            Text(
                                text = "Privacy Policy (sparkingpathshala.in/privacy-policy)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Last Updated: January 1, 2027",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Student Data Protection:\n" +
                                    "Sparking Pathshala is committed to protecting student and educator privacy. We only collect minimal academic and account data required for coaching delivery, including student name, class standard, contact details, parent/guardian mobile (for minors), quiz submissions, homework, fee receipts, and admission or Free Weekly AI Course applications.\n\n" +
                                    "2. Zero Data Selling & Advertising:\n" +
                                    "We never sell, rent, or trade student personal records or academic scores to advertisers or third-party marketing brokers.\n\n" +
                                    "3. Local Data Security & Encryption:\n" +
                                    "Credentials, authentication tokens, and local database records are protected using AES-256 GCM (Google Tink) and SQLCipher encryption. Network traffic to sparkingpathshala.in uses TLS 1.3 with certificate transparency.\n\n" +
                                    "4. Session Security & 7-Day Auto-Logout:\n" +
                                    "Login sessions automatically expire after 7 days to protect shared mobile devices. Temporary passwords issued after admission approval must be changed on first login.\n\n" +
                                    "5. Verification & Abuse Protection:\n" +
                                    "Signup verification emails are rate-limited (maximum 2 resends per minute). Public registration forms use Cloudflare Turnstile verification inside a restricted in-app viewer to prevent bot spam and duplicate submissions.\n\n" +
                                    "6. Account Deletion & Right to Erasure:\n" +
                                    "Students or guardians may permanently delete their account and associated data at any time via Profile → Delete Account, or by emailing privacy@sparkingpathshala.in.\n\n" +
                                    "7. Grievance Redressal Officer (DPDP Act, 2027 Update):\n" +
                                    "Designation: Data Protection & Grievance Officer\n" +
                                    "Email: privacy@sparkingpathshala.in / admin@sparkingpathshala.in\n" +
                                    "Resolution: Acknowledgment within 24 hours, statutory resolution within 15 days.\n\n" +
                                    "© 2027 Sparking Pathshala. All rights reserved.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        1 -> {
                            Text(
                                text = "Terms of Use (sparkingpathshala.in/terms)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Effective Date: January 1, 2027",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Educational License:\n" +
                                    "All study materials, practice question banks, homework assignments, quizzes, and resources provided by Sparking Pathshala are the intellectual property of Sparking Pathshala and its faculty, licensed strictly for personal, non-commercial student learning.\n\n" +
                                    "2. Account Eligibility & Security:\n" +
                                    "Users must provide accurate details, keep login credentials confidential, complete email verification where required, and replace temporary admission passwords upon first sign-in.\n\n" +
                                    "3. Prohibited Conduct & Anti-Abuse:\n" +
                                    "Unauthorized redistribution, scraping, re-uploading to third-party platforms, credential sharing, duplicate spam submissions, bypassing human verification or rate limits, or attempting to compromise platform infrastructure is strictly prohibited and may result in immediate suspension.\n\n" +
                                    "4. Code of Conduct & Academic Integrity:\n" +
                                    "Students participating in doubt tickets, homework submissions, and quizzes must maintain academic honesty, mutual respect, and courteous communication.\n\n" +
                                    "5. Admission & Free Weekly AI Course Forms:\n" +
                                    "Submission of an Admission Registration or Free Weekly AI Course application does not guarantee enrollment or seat allocation; final approval rests with Sparking Pathshala administration after verification.\n\n" +
                                    "6. Policy & Service Updates:\n" +
                                    "These terms apply for 2027 and may be updated as platform features evolve. Continued use of the app constitutes acceptance of updated terms.\n\n" +
                                    "© 2027 Sparking Pathshala. All rights reserved.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        else -> {
                            Text(
                                text = "Data Consent & Parental Agreement",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Effective Date: January 1, 2027",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Educational Processing Consent:\n" +
                                    "By creating an account or submitting a registration form, you consent to the processing of student information (including quiz results, attendance logs, homework, fee records, and faculty notifications) strictly for delivering and improving educational services.\n\n" +
                                    "2. Minors & Parent/Guardian Authorization:\n" +
                                    "For students under 18 years of age (Classes 1–12), registration requires a parent or legal guardian's 10-digit mobile number and explicit consent. Parents/guardians may review records, attendance, and enrollment status at any time.\n\n" +
                                    "3. Transactional Communications:\n" +
                                    "You consent to receive essential service emails only (email verification links, admission approval credentials, AI course seat confirmations, and password resets). We do not send third-party promotional spam.\n\n" +
                                    "4. Withdrawal of Consent & Data Erasure:\n" +
                                    "Consent may be withdrawn at any time by deleting the account in Profile → Delete Account or emailing privacy@sparkingpathshala.in.\n\n" +
                                    "5. Regulatory Compliance (2027):\n" +
                                    "Sparking Pathshala operates in compliance with India's Digital Personal Data Protection (DPDP) Act and child-privacy safeguards.\n\n" +
                                    "© 2027 Sparking Pathshala. All rights reserved.",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val url = when (selectedTab) {
                        0 -> "https://sparkingpathshala.in/privacy-policy"
                        1 -> "https://sparkingpathshala.in/terms"
                        else -> "https://sparkingpathshala.in"
                    }
                    try {
                        uriHandler.openUri(url)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Unable to open browser link.", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Open on sparkingpathshala.in", fontSize = 12.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
