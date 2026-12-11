package com.sparkingpathshala.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class PressMotionState(
    val interactionSource: MutableInteractionSource,
    val scale: Float,
    val elevation: Dp
)

@Composable
internal fun rememberPressMotionState(
    defaultElevation: Dp,
    pressedElevation: Dp = 1.dp,
    pressedScale: Float = 0.965f,
    labelPrefix: String = "btn"
): PressMotionState {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "${labelPrefix}_scale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isPressed) pressedElevation else defaultElevation,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "${labelPrefix}_elevation"
    )

    return PressMotionState(interactionSource, scale, elevation)
}

private fun tonalVerticalGradient(baseColor: Color): Brush {
    val lightTint = baseColor.copy(alpha = 0.95f)
    val darkTint = Color(
        red = (baseColor.red * 0.72f).coerceIn(0f, 1f),
        green = (baseColor.green * 0.72f).coerceIn(0f, 1f),
        blue = (baseColor.blue * 0.72f).coerceIn(0f, 1f),
        alpha = baseColor.alpha
    )
    return Brush.verticalGradient(listOf(lightTint, baseColor, darkTint))
}

@Composable
fun AppPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerGradient: Brush = Brush.verticalGradient(
        colors = listOf(BrandPrimary, Color(0xFF1D4ED8))
    ),
    shape: Shape = RoundedCornerShape(16.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    val motion = rememberPressMotionState(defaultElevation = 4.dp, labelPrefix = "primary_btn")
    val shadowColor = Color(0xFF1D4ED8).copy(alpha = if (enabled) 0.28f else 0.05f)
    val groundShadow = Color.Black.copy(alpha = if (enabled) 0.15f else 0.03f)

    val activeGradient = if (enabled) {
        containerGradient
    } else {
        Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF64748B)))
    }

    val topBorder = if (enabled) {
        BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.05f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = motion.scale
                scaleY = motion.scale
            }
            .shadow(
                elevation = motion.elevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = groundShadow
            ),
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = Color.White,
        border = topBorder,
        interactionSource = motion.interactionSource
    ) {
        Box(
            modifier = Modifier
                .background(activeGradient)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

@Composable
fun AppPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    AppPrimaryButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerGradient = tonalVerticalGradient(containerColor),
        shape = shape,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun AppPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = BrandPrimary,
    gradientColors: List<Color>? = null,
    textColor: Color = Color.White
) {
    val gradient = if (gradientColors != null) {
        Brush.verticalGradient(gradientColors)
    } else {
        tonalVerticalGradient(containerColor)
    }
    AppPrimaryButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerGradient = gradient,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    strokeColor: Color = MaterialTheme.colorScheme.primary,
    backgroundColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) {
    val motion = rememberPressMotionState(defaultElevation = 3.dp, labelPrefix = "outlined_btn")
    val isPressed by motion.interactionSource.collectIsPressedAsState()

    val bevelBorder = if (enabled) {
        BorderStroke(
            1.5.dp,
            Brush.verticalGradient(
                colors = listOf(
                    strokeColor.copy(alpha = 0.9f),
                    strokeColor.copy(alpha = 0.45f)
                )
            )
        )
    } else {
        BorderStroke(1.dp, Color.Gray.copy(alpha = 0.3f))
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = motion.scale
                scaleY = motion.scale
            }
            .shadow(
                elevation = motion.elevation,
                shape = shape,
                ambientColor = strokeColor.copy(alpha = if (enabled) 0.15f else 0.03f),
                spotColor = Color.Black.copy(alpha = if (enabled) 0.10f else 0.02f)
            ),
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        border = bevelBorder,
        interactionSource = motion.interactionSource
    ) {
        Box(
            modifier = Modifier
                .background(
                    if (isPressed) backgroundColor.copy(alpha = (backgroundColor.alpha * 1.8f).coerceAtMost(0.4f))
                    else backgroundColor
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

@Composable
fun AppOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = MaterialTheme.colorScheme.primary,
    textColor: Color = borderColor
) {
    AppOutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        strokeColor = borderColor,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun AppCircleIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    tint: Color = Color.White,
    backgroundGradient: Brush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.12f)
        )
    ),
    badgeCount: Int = 0
) {
    val motion = rememberPressMotionState(
        defaultElevation = 4.dp,
        pressedScale = 0.92f,
        labelPrefix = "icon_btn"
    )

    val specularBorder = BorderStroke(
        1.2.dp,
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.60f),
                Color.White.copy(alpha = 0.15f)
            )
        )
    )

    Surface(
        onClick = onClick,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = motion.scale
                scaleY = motion.scale
            }
            .shadow(
                elevation = motion.elevation,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.35f)
            ),
        enabled = enabled,
        shape = CircleShape,
        color = Color.Transparent,
        border = specularBorder,
        interactionSource = motion.interactionSource
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundGradient),
            contentAlignment = Alignment.Center
        ) {
            if (badgeCount > 0) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = StatusError,
                            contentColor = Color.White
                        ) {
                            Text(
                                text = if (badgeCount > 99) "99+" else "$badgeCount",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(iconSize)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
