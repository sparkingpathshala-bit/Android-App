package com.sparkingpathshala.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.ui.theme.SparkingIconBox
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever

/**
 * Standard confirmation dialog for logging out.
 */
@Composable
fun LogoutConfirmationDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!show) return
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            SparkingIconBox(
                icon = Icons.AutoMirrored.Filled.Logout,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                iconTint = MaterialTheme.colorScheme.error,
                boxSize = 48.dp,
                iconSize = 24.dp,
                cornerRadius = 16.dp
            )
        },
        title = {
            Text(
                "Log Out of Account",
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                "Are you sure you want to log out? You will need to sign in again to access your live quizzes, homework, and study material.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Log Out", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Keep Signed In", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

/**
 * Standard confirmation dialog for account deletion complying with Play Store data safety guidelines.
 */
@Composable
fun DeleteAccountConfirmationDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!show) return
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            SparkingIconBox(
                icon = Icons.Default.DeleteForever,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                iconTint = MaterialTheme.colorScheme.error,
                boxSize = 48.dp,
                iconSize = 24.dp,
                cornerRadius = 16.dp
            )
        },
        title = {
            Text(
                "Delete Account Permanently?",
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                "This action cannot be undone. All your student records, fees history, test scores, homework submissions, and doubts will be permanently removed.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete permanently", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

/**
 * Reusable empty-state placeholder for lists and filtered views.
 */
@Composable
fun EmptyStateView(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Default.Inbox,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onAction: (() -> Unit)? = null
) {
    val finalAction = onAction ?: onActionClick
    val resolvedModifier = if (modifier == Modifier) {
        Modifier.fillMaxWidth().padding(32.dp)
    } else {
        modifier
    }
    Column(
        modifier = resolvedModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        if (!actionLabel.isNullOrBlank() && finalAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = finalAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
    }
}

/**
 * Required form field indicator (*)
 */
@Composable
fun RequiredFieldLabel(
    label: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    fontSize: Int = 13
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, fontWeight = FontWeight.Bold, color = textColor, fontSize = fontSize.sp)
        Text(text = " *", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error, fontSize = fontSize.sp)
    }
}

/**
 * Resilient class-matching utility to ensure student materials, homework, and quizzes
 * match seamlessly across standard notations (e.g. "Class 8", "Class 8th", "8th", "8").
 */
fun isClassMatch(targetClass: String?, userClass: String?): Boolean {
    val target = targetClass?.trim() ?: ""
    val user = userClass?.trim() ?: ""
    if (target.isEmpty() || user.isEmpty()) return true
    if (target.equals("All", ignoreCase = true) || target.equals("All Classes", ignoreCase = true)) return true
    if (user.equals("All", ignoreCase = true) || user.equals("All Classes", ignoreCase = true)) return true
    if (target.equals(user, ignoreCase = true)) return true

    // Extract digits if present (e.g. "Class 8" vs "8th")
    val targetDigits = Regex("\\d+").find(target)?.value
    val userDigits = Regex("\\d+").find(user)?.value
    if (targetDigits != null && userDigits != null) {
        return targetDigits == userDigits
    }

    val cleanTarget = target.lowercase().replace("class", "").replace("th", "").replace("st", "").replace("nd", "").replace("rd", "").trim()
    val cleanUser = user.lowercase().replace("class", "").replace("th", "").replace("st", "").replace("nd", "").replace("rd", "").trim()
    return cleanTarget.contains(cleanUser) || cleanUser.contains(cleanTarget)
}

/**
 * Recursively calculates file/directory storage size.
 */
fun getDirectorySize(dir: java.io.File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var size = 0L
    dir.listFiles()?.forEach { file ->
        size += if (file.isDirectory) getDirectorySize(file) else file.length()
    }
    return size
}
