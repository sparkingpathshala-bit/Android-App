package com.sparkingpathshala.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sparkingpathshala.app.ui.theme.AppDangerButton
import com.sparkingpathshala.app.ui.theme.AppPrimaryButton
import com.sparkingpathshala.app.ui.theme.LocalThemeIsDark
import com.sparkingpathshala.app.ui.theme.SemanticTone
import com.sparkingpathshala.app.ui.theme.SparkingIconBox
import com.sparkingpathshala.app.ui.theme.semanticSurfaceColors
import androidx.compose.material.icons.automirrored.filled.Logout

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
            AppDangerButton(
                text = "Log Out",
                onClick = {
                    onDismiss()
                    onConfirm()
                }
            )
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
            AppDangerButton(
                text = "Delete Permanently",
                onClick = {
                    onDismiss()
                    onConfirm()
                }
            )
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
            AppPrimaryButton(
                text = actionLabel,
                onClick = finalAction
            )
        }
    }
}

@Composable
fun AppEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector = Icons.Default.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    EmptyStateView(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        icon = icon,
        actionLabel = actionLabel,
        onAction = onAction
    )
}

/**
 * Unified surface TopAppBar with subtle bottom hairline (used on all non-Home/Drawer screens).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    subtitle: String? = null,
    onNavigationClick: (() -> Unit)? = null,
    isDrawerMenu: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val isDark = LocalThemeIsDark.current
    val containerColor = if (isDark) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface
    Column(modifier = Modifier.fillMaxWidth()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (onNavigationClick != null) {
                    IconButton(onClick = onNavigationClick) {
                        Icon(
                            imageVector = if (isDrawerMenu) Icons.Default.Menu else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isDrawerMenu) "Open menu" else "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = containerColor,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                actionIconContentColor = MaterialTheme.colorScheme.onSurface
            )
        )
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        )
    }
}

/**
 * Standardized single-line 52.dp search field with consistent Dark/Light contrast.
 */
@Composable
fun AppSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                text = placeholder,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            cursorColor = MaterialTheme.colorScheme.primary
        )
    )
}

/**
 * Unified filter chip using PrimaryContainer + BrandPrimary stroke when selected,
 * and SurfaceCard + SurfaceBorder when unselected.
 */
@Composable
fun AppFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val borderColor = if (selected) primary else MaterialTheme.colorScheme.outline
    val contentColor = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant

    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = if (leadingIcon != null) {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor
                )
            }
        } else null,
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = container,
            selectedLabelColor = contentColor,
            selectedLeadingIconColor = contentColor,
            containerColor = container,
            labelColor = contentColor,
            iconColor = contentColor
        ),
        border = BorderStroke(1.dp, borderColor)
    )
}

/**
 * Semantic status pill that automatically uses subtle tinted dark surfaces in Dark Mode.
 */
@Composable
fun AppStatusBadge(
    text: String,
    tone: SemanticTone,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = semanticSurfaceColors(tone)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = colors.container,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.content,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.content,
                maxLines = 1
            )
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
