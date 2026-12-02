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
                    text = "Official policies hosted on sparkingpathshala.in",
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Student Data Protection:\n" +
                                    "Sparking Pathshala is committed to protecting student and educator privacy. We only collect the minimal academic and account data required for coaching delivery, including student name, class standard, contact details, quiz submissions, homework, and fee receipts.\n\n" +
                                    "2. Zero Data Selling & Advertising:\n" +
                                    "We never sell, rent, or trade student personal records or academic scores to advertisers or third-party marketing brokers.\n\n" +
                                    "3. Local Data Security & Encryption:\n" +
                                    "All sensitive credentials, authentication tokens, and downloaded notes are stored with AES-256 GCM encryption. Communications to sparkingpathshala.in utilize TLS 1.3 encryption.\n\n" +
                                    "4. 7-Day Auto-Logout & Session Security:\n" +
                                    "Student login sessions remain active for up to 7 days of inactivity. Tokens automatically expire after 7 days to protect account privacy on shared mobile devices.\n\n" +
                                    "5. Account Deletion & Right to Forget:\n" +
                                    "Students or guardians have the right to request permanent account deletion at any time via the Profile screen or by contacting privacy@sparkingpathshala.in.\n\n" +
                                    "6. Grievance Redressal Officer (DPDP Act 2023):\n" +
                                    "Designation: Data Protection & Grievance Officer\n" +
                                    "Email: privacy@sparkingpathshala.in / admin@sparkingpathshala.in\n" +
                                    "Resolution: Acknowledgment within 24 hours, statutory resolution within 15 days.",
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Educational License:\n" +
                                    "All study materials, practice question banks, homework assignments, and video tutorials available through Sparking Pathshala are the intellectual property of Sparking Pathshala and its faculty. They are provided solely for personal student learning.\n\n" +
                                    "2. Prohibited Conduct:\n" +
                                    "Unauthorized redistribution, bulk scraping, re-uploading to commercial websites, sharing account credentials, or attempting to compromise the platform infrastructure is strictly prohibited and subject to immediate suspension.\n\n" +
                                    "3. Code of Conduct:\n" +
                                    "Students engaging in doubt ticket discussions and quiz forums must uphold academic integrity, mutual respect, and courteous communication.",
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "1. Educational Processing Consent:\n" +
                                    "By creating an account, you consent to the collection and processing of student information (including performance telemetry, quiz results, attendance records, and faculty notifications) to enhance individual learning progression.\n\n" +
                                    "2. Minors and Guardian Authorization:\n" +
                                    "For students under 18 years of age, registration implies consent and authorization from a parent or legal guardian. Parents have full authority to review records, inspect attendance, and manage student enrollment.\n\n" +
                                    "3. Continuous Compliance:\n" +
                                    "Sparking Pathshala operates in compliance with India's Digital Personal Data Protection (DPDP) Act and student child privacy standards.",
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
