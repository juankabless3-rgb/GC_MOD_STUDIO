package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.BinaryUtils
import com.example.core.HexDumpLine
import com.example.ui.theme.GcCyan
import com.example.ui.theme.GcIndigo
import com.example.ui.theme.GcObsidian
import com.example.ui.theme.GcOutline
import com.example.ui.theme.GcOutlineSubtle
import com.example.ui.theme.GcPanel
import com.example.ui.theme.GcPanelElevated
import com.example.ui.theme.GcSuccess
import com.example.ui.theme.GcTextMuted
import com.example.ui.theme.GcWarning
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.viewmodel.ActiveOperationState

/**
 * Subtle cyber-grid backdrop drawn behind screen content for authentic hardware-lab atmosphere.
 */
fun Modifier.cyberGridBackground(): Modifier = this.drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(GcObsidian, Color(0xFF0C1223), GcObsidian)
        )
    )
    val step = 34.dp.toPx()
    val gridColor = Color(0xFF1A2542).copy(alpha = 0.28f)
    var x = 0f
    while (x <= size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

/**
 * Custom geometric isometric cube + glowing optical disc emblem drawn on Canvas.
 */
@Composable
fun BrandCubeIcon(
    modifier: Modifier = Modifier,
    sizeDp: Int = 34
) {
    androidx.compose.foundation.Canvas(modifier = modifier.size(sizeDp.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.44f
        val top = Offset(cx, cy - r)
        val topRight = Offset(cx + r * 0.87f, cy - r * 0.5f)
        val bottomRight = Offset(cx + r * 0.87f, cy + r * 0.5f)
        val bottom = Offset(cx, cy + r)
        val bottomLeft = Offset(cx - r * 0.87f, cy + r * 0.5f)
        val topLeft = Offset(cx - r * 0.87f, cy - r * 0.5f)

        val topFace = androidx.compose.ui.graphics.Path().apply {
            moveTo(top.x, top.y); lineTo(topRight.x, topRight.y)
            lineTo(cx, cy); lineTo(topLeft.x, topLeft.y); close()
        }
        val leftFace = androidx.compose.ui.graphics.Path().apply {
            moveTo(topLeft.x, topLeft.y); lineTo(cx, cy)
            lineTo(bottom.x, bottom.y); lineTo(bottomLeft.x, bottomLeft.y); close()
        }
        val rightFace = androidx.compose.ui.graphics.Path().apply {
            moveTo(topRight.x, topRight.y); lineTo(bottomRight.x, bottomRight.y)
            lineTo(bottom.x, bottom.y); lineTo(cx, cy); close()
        }
        drawPath(topFace, color = GcIndigo.copy(alpha = 0.88f))
        drawPath(leftFace, color = Color(0xFF176BFF).copy(alpha = 0.72f))
        drawPath(rightFace, color = GcCyan.copy(alpha = 0.45f))
        drawCircle(
            color = GcCyan,
            radius = r * 0.28f,
            center = Offset(cx, cy),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.06f)
        )
    }
}

@Composable
fun TechPanelCard(
    modifier: Modifier = Modifier,
    borderColor: Color = GcOutline,
    containerColor: Color = GcPanel.copy(alpha = 0.92f),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun PulseIndicatorDot(
    color: Color = GcCyan,
    active: Boolean = true,
    sizeDp: Int = 8
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = if (active) 0.45f else 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun GlowStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    pulse: Boolean = false
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.48f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (pulse) {
            PulseIndicatorDot(color = color, sizeDp = 6)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TelemetryMetricTile(
    label: String,
    value: String,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    sublabel: String? = null
) {
    TechPanelCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.35f),
        containerColor = GcPanel
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = GcTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!sublabel.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(listOf(GcCyan, GcIndigo))
                    )
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (badge != null) {
                GlowStatusPill(text = badge, color = GcCyan)
            }
        }
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = GcCyan,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun KeyValueMonoRow(
    key: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
fun ScanProgressBanner(
    state: ActiveOperationState,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = state.isRunning) {
        TechPanelCard(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            borderColor = GcCyan.copy(alpha = 0.6f),
            containerColor = GcPanelElevated
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    PulseIndicatorDot(color = GcCyan, sizeDp = 8)
                    Text(
                        text = state.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.elapsedMs > 0L) {
                        "${(state.progress * 100).toInt()}% • ${BinaryUtils.formatDuration(state.elapsedMs)}"
                    } else {
                        "${(state.progress * 100).toInt()}%"
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                    color = GcCyan
                )
                if (state.canCancel && onCancel != null) {
                    androidx.compose.material3.IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_operation_button")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cancelar operación",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = GcCyan,
                trackColor = GcOutlineSubtle
            )
        }
    }
}

@Composable
fun HexDumpView(
    lines: List<HexDumpLine>,
    uppercase: Boolean = true,
    modifier: Modifier = Modifier
) {
    val hScroll = rememberScrollState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF070A12))
            .border(1.dp, GcOutlineSubtle, RoundedCornerShape(12.dp))
            .horizontalScroll(hScroll)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (lines.isEmpty()) {
                Text(
                    text = "Sin bytes para mostrar.",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = GcTextMuted
                )
            } else {
                Text(
                    text = "OFFSET      00 01 02 03 04 05 06 07  08 09 0A 0B 0C 0D 0E 0F  ASCII",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = GcIndigo
                )
                lines.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = BinaryUtils.formatHex(line.offset, minDigits = 8, uppercase = uppercase),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = GcCyan
                        )
                        Text(
                            text = line.hexBytes,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = line.asciiText,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = GcWarning
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateArtPanel(
    drawableRes: Int,
    contentDescription: String,
    title: String,
    message: String,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null,
    ctaTestTag: String = "empty_cta_button",
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
    TechPanelCard(
        modifier = modifier,
        borderColor = GcOutlineSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = drawableRes,
                contentDescription = contentDescription,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, GcOutlineSubtle, RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (ctaLabel != null && onCtaClick != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onCtaClick,
                    colors = ButtonDefaults.buttonColors(containerColor = GcIndigo),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(ctaTestTag)
                ) {
                    Text(ctaLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

fun severityColor(severity: String): Color = when (severity.uppercase()) {
    "OK", "SUCCESS" -> GcSuccess
    "WARN", "WARNING" -> GcWarning
    "ERROR" -> Color(0xFFFF5252)
    else -> GcCyan
}
