package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Compact normalized stroke codec (`x,y;x,y|x,y;x,y` in 0.000..1.000 canvas coordinates)
 * so touch-drawn customer signatures persist cleanly inside WorkOrder JSON & Firestore.
 */
object SignatureStrokeCodec {
    fun encode(strokes: List<List<Offset>>, canvasSize: IntSize): String {
        if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return ""
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        return strokes
            .filter { it.isNotEmpty() }
            .joinToString("|") { stroke ->
                // Downsample dense drag events cleanly to keep serialized payloads compact
                val step = (stroke.size / 48).coerceAtLeast(1)
                stroke.filterIndexed { idx, _ -> idx % step == 0 || idx == stroke.lastIndex }
                    .joinToString(";") { pt ->
                        val nx = (pt.x / w).coerceIn(0f, 1f)
                        val ny = (pt.y / h).coerceIn(0f, 1f)
                        String.format(Locale.US, "%.3f,%.3f", nx, ny)
                    }
            }
    }

    fun decodeNormalized(encoded: String): List<List<Offset>> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split("|").mapNotNull { strokeStr ->
            val pts = strokeStr.split(";").mapNotNull { pair ->
                val parts = pair.split(",")
                if (parts.size != 2) return@mapNotNull null
                val x = parts[0].toFloatOrNull() ?: return@mapNotNull null
                val y = parts[1].toFloatOrNull() ?: return@mapNotNull null
                Offset(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            }
            pts.takeIf { it.isNotEmpty() }
        }
    }
}

/**
 * Touch-drawable Digital Signature Pad with signature baseline, smooth ink rendering,
 * clear control, and compact normalized stroke output.
 */
@Composable
fun DigitalSignaturePad(
    signatureStrokeData: String,
    onSignatureChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    padHeightDp: Int = 136
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val preloadedNormalized = remember(signatureStrokeData) {
        SignatureStrokeCodec.decodeNormalized(signatureStrokeData)
    }

    val hasInk = strokes.isNotEmpty() || activeStroke.isNotEmpty() || preloadedNormalized.isNotEmpty()
    val inkColor = MaterialTheme.colorScheme.onSurface
    val guideColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Draw,
                    contentDescription = "Digital signature pad",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (readOnly) "Verified Customer Signature" else "Sign With Finger Below",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (!readOnly && hasInk) {
                TextButton(
                    onClick = {
                        strokes.clear()
                        activeStroke = emptyList()
                        onSignatureChanged("")
                    },
                    modifier = Modifier.testTag("signature_pad_clear_btn")
                ) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear signature", modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(
                width = 1.25.dp,
                color = if (hasInk) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(padHeightDp.dp)
                .clip(RoundedCornerShape(14.dp))
                .testTag("digital_signature_pad")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .onSizeChanged { canvasSize = it }
                    .then(
                        if (readOnly) {
                            Modifier
                        } else {
                            Modifier.pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        activeStroke = listOf(startOffset)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke = activeStroke + change.position
                                    },
                                    onDragEnd = {
                                        if (activeStroke.isNotEmpty()) {
                                            strokes.add(activeStroke)
                                            activeStroke = emptyList()
                                            onSignatureChanged(SignatureStrokeCodec.encode(strokes, canvasSize))
                                        }
                                    },
                                    onDragCancel = {
                                        if (activeStroke.isNotEmpty()) {
                                            strokes.add(activeStroke)
                                            activeStroke = emptyList()
                                            onSignatureChanged(SignatureStrokeCodec.encode(strokes, canvasSize))
                                        }
                                    }
                                )
                            }
                        }
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Dotted signature baseline
                    val baselineY = size.height * 0.78f
                    drawLine(
                        color = guideColor,
                        start = Offset(24f, baselineY),
                        end = Offset(size.width - 24f, baselineY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    val strokeStyle = Stroke(
                        width = 6f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )

                    fun drawPoints(pts: List<Offset>) {
                        if (pts.isEmpty()) return
                        if (pts.size == 1) {
                            drawCircle(color = inkColor, radius = 3.5f, center = pts.first())
                            return
                        }
                        val path = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                lineTo(pts[i].x, pts[i].y)
                            }
                        }
                        drawPath(path = path, color = inkColor, style = strokeStyle)
                    }

                    if (strokes.isEmpty() && activeStroke.isEmpty() && preloadedNormalized.isNotEmpty()) {
                        preloadedNormalized.forEach { normStroke ->
                            drawPoints(normStroke.map { Offset(it.x * size.width, it.y * size.height) })
                        }
                    } else {
                        strokes.forEach { drawPoints(it) }
                        if (activeStroke.isNotEmpty()) {
                            drawPoints(activeStroke)
                        }
                    }
                }

                if (!hasInk && !readOnly) {
                    Text(
                        text = "X  Sign here to authorize repair estimate",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 14.dp, bottom = 14.dp)
                    )
                }
            }
        }
    }
}
