package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ColorMode
import com.example.data.model.ConnectionType
import com.example.data.model.LivePrintState
import com.example.data.model.PrintPhase
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val PrinterChassisDark = Color(0xFF0E1729)
private val PrinterChassisMid = Color(0xFF1A2842)
private val PrinterSlotDark = Color(0xFF070C17)
private val PrinterGoldAccent = Color(0xFFD6A832)
private val PrinterGoldBright = Color(0xFFF2C94C)
private val PrinterLedCyan = Color(0xFF38BDF8)
private val CancelButtonRed = Color(0xFFD92D20)

/**
 * Elevated Print Status Hero Card with animated dark-navy hardware printer graphic,
 * sliding golden print-head carriage, live emerging photo/PDF thumbnail synchronized
 * to real transfer/raster progress, progress readout, and instant Cancel / Retry actions.
 */
@Composable
fun AnimatedPrinterStatusCard(
    state: LivePrintState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = state.phase in listOf(
        PrintPhase.PREPARING,
        PrintPhase.CONNECTING,
        PrintPhase.TRANSMITTING,
        PrintPhase.PRINTING_ON_DEVICE
    )
    val isSentToPrinter = state.phase == PrintPhase.SENT_TO_PRINTER
    val isCompleted = state.phase == PrintPhase.COMPLETED
    val isFailed = state.phase == PrintPhase.FAILED
    val isCancelled = state.phase == PrintPhase.CANCELLED
    val isIdle = state.phase == PrintPhase.IDLE

    // Load a lightweight live thumbnail of the actual PDF page 1 or photo being printed
    var previewBitmap by remember(state.filePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(state.filePath, state.mimeType) {
        previewBitmap = if (state.filePath.isNotBlank()) {
            withContext(Dispatchers.IO) { loadPrintPreviewThumbnail(state.filePath, state.mimeType) }
        } else null
    }

    val targetProgress = when {
        isCompleted || isSentToPrinter -> 1f
        state.progressPercent != null -> (state.progressPercent.coerceIn(0, 100) / 100f)
        isActive -> 0.15f
        else -> 0f
    }
    val smoothProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "print_progress_smooth"
    )

    val infinite = rememberInfiniteTransition(label = "printer_hardware_anim")
    val carriagePos by infinite.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "print_head_carriage"
    )
    val ledPulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "led_pulse"
    )

    val headingTitle = when {
        isCompleted -> "PRINTING COMPLETED"
        isSentToPrinter -> "SENT TO PRINTER"
        isFailed && state.isPaperUnavailable -> "PAPER UNAVAILABLE"
        isFailed && state.isPrinterOffline -> "PRINTER OFFLINE"
        isFailed -> "PRINTING FAILED"
        isCancelled -> "PRINTING CANCELLED"
        isIdle -> "PRINTER READY"
        else -> "PRINTING"
    }

    val stageCaption = when {
        isCompleted -> "CONFIRMED COMPLETED BY PRINTER"
        isSentToPrinter -> "100% SENT — PAPER OUTPUT IN PROGRESS"
        isFailed -> (state.diagnosticSummary ?: "PRINT JOB STOPPED").uppercase()
        isCancelled -> "PRINT JOB CANCELLED BY USER"
        isIdle -> "SELECT ANY PDF OR PHOTO TO START"
        state.phase == PrintPhase.PREPARING -> "HARDWARE RASTERIZING..."
        state.phase == PrintPhase.CONNECTING -> when (state.printer?.connectionType) {
            ConnectionType.USB_OTG -> "CONNECTING VIA USB OTG..."
            ConnectionType.BLUETOOTH_SPP, ConnectionType.BLUETOOTH_BLE -> "CONNECTING VIA BLUETOOTH..."
            ConnectionType.WIFI_DIRECT -> "CONNECTING WI-FI DIRECT..."
            else -> "CONNECTING VIA WI-FI..."
        }
        state.phase == PrintPhase.TRANSMITTING -> "SENDING TO PRINTER..."
        state.phase == PrintPhase.PRINTING_ON_DEVICE -> "PRINTING ON DEVICE..."
        else -> "PROCESSING PRINT JOB..."
    }

    val accentColor = when {
        isCompleted -> StatusGreen
        isFailed -> StatusRed
        isCancelled -> StatusAmber
        isSentToPrinter -> MaterialTheme.colorScheme.primary
        else -> PrinterGoldAccent
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(28.dp), clip = false)
            .testTag("animated_print_status_card"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top "PRINT STATUS" label
            Text(
                text = "PRINT STATUS",
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 2.4.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Elevated App Logo Tile
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    EasyPrintBrandLogo(
                        size = 46.dp,
                        paperProgress = if (isActive) carriagePos else 0.7f
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bold Status Title
            Text(
                text = headingTitle,
                style = MaterialTheme.typography.headlineSmall.copy(
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = when {
                    isCompleted -> StatusGreen
                    isFailed -> StatusRed
                    isCancelled -> StatusAmber
                    else -> MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Animated Dark-Navy Hardware Printer + Emerging Real Thumbnail
            AnimatedPrinterHardwareIllustration(
                previewBitmap = previewBitmap,
                isGrayscale = state.options.colorMode == ColorMode.GRAYSCALE,
                isActive = isActive,
                isCompleted = isCompleted || isSentToPrinter,
                isFailed = isFailed,
                carriagePosition = if (isActive) carriagePos else 0.5f,
                ledPulse = if (isActive) ledPulse else 1f,
                paperFeedFraction = when {
                    isCompleted || isSentToPrinter -> 1f
                    isIdle -> 0.25f
                    else -> (0.18f + smoothProgress * 0.82f).coerceIn(0.18f, 1f)
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Golden / Status Stage Caption
            Text(
                text = stageCaption,
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 2.0.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accentColor,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Crisp Horizontal Progress Bar
            if (!isIdle) {
                if (state.progressPercent != null || isCompleted || isSentToPrinter) {
                    LinearProgressIndicator(
                        progress = { smoothProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .testTag("print_progress_bar"),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else if (isActive) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .testTag("print_progress_bar"),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bold PROGRESS: XX% readout
                val progressText = when {
                    isCompleted -> "PROGRESS: 100% CONFIRMED"
                    isSentToPrinter -> "PROGRESS: 100% SENT"
                    isFailed -> "PROGRESS: STOPPED"
                    isCancelled -> "PROGRESS: CANCELLED"
                    state.progressPercent != null -> "PROGRESS: ${state.progressPercent}%"
                    else -> "PROGRESS: POLLING PRINTER..."
                }
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = when {
                        isCompleted -> StatusGreen
                        isFailed -> StatusRed
                        else -> MaterialTheme.colorScheme.primary
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("print_progress_text")
                )

                Spacer(modifier = Modifier.height(18.dp))
            }

            // Primary Action Footer: Bold Red CANCEL PRINTING while active, or RETRY / DONE
            if (isActive) {
                Button(
                    onClick = onCancel,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CancelButtonRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_print_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cancel,
                        contentDescription = "Cancel printing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "CANCEL PRINTING",
                        style = MaterialTheme.typography.titleSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if ((isFailed || isCancelled || isSentToPrinter) && state.printer != null) {
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("retry_print_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry printing",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSentToPrinter) "PRINT AGAIN" else "RETRY",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDone,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("done_print_button")
                    ) {
                        Text(
                            text = if (isCompleted || isSentToPrinter) "DONE" else "CLOSE",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedPrinterHardwareIllustration(
    previewBitmap: Bitmap?,
    isGrayscale: Boolean,
    isActive: Boolean,
    isCompleted: Boolean,
    isFailed: Boolean,
    carriagePosition: Float,
    ledPulse: Float,
    paperFeedFraction: Float
) {
    val rimColor = when {
        isCompleted -> StatusGreen
        isFailed -> StatusRed
        else -> PrinterGoldAccent
    }
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    Box(
        modifier = Modifier
            .width(236.dp)
            .height(216.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Layer 1: Dark Navy Hardware Printer Silhouette, Panel, LEDs & Sliding Carriage
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Top Paper Input Tray (recessed dark navy)
            val topTrayW = w * 0.62f
            val topTrayLeft = (w - topTrayW) / 2f
            drawRoundRect(
                color = PrinterChassisDark,
                topLeft = Offset(topTrayLeft, 4.dp.toPx()),
                size = Size(topTrayW, 38.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
            )

            // 2. Lower Output Paper Catch Tray
            val outTrayW = w * 0.68f
            val outTrayLeft = (w - outTrayW) / 2f
            drawRoundRect(
                color = PrinterChassisDark,
                topLeft = Offset(outTrayLeft, 102.dp.toPx()),
                size = Size(outTrayW, 110.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            )

            // 3. Main Printer Chassis Body
            val bodyTop = 32.dp.toPx()
            val bodyHeight = 84.dp.toPx()
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(PrinterChassisMid, PrinterChassisDark),
                    startY = bodyTop,
                    endY = bodyTop + bodyHeight
                ),
                topLeft = Offset(4.dp.toPx(), bodyTop),
                size = Size(w - 8.dp.toPx(), bodyHeight),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
            )
            // Metallic Gold / Status Trim Outline
            drawRoundRect(
                color = rimColor.copy(alpha = 0.85f),
                topLeft = Offset(4.dp.toPx(), bodyTop),
                size = Size(w - 8.dp.toPx(), bodyHeight),
                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )

            // 4. Status LED Dots (top right of printer panel)
            val ledY = bodyTop + 18.dp.toPx()
            drawCircle(
                color = if (isFailed) StatusRed else PrinterLedCyan.copy(alpha = if (isActive) ledPulse else 1f),
                radius = 4.dp.toPx(),
                center = Offset(w - 34.dp.toPx(), ledY)
            )
            drawCircle(
                color = when {
                    isCompleted -> StatusGreen
                    isFailed -> StatusRed.copy(alpha = 0.45f)
                    else -> PrinterGoldBright.copy(alpha = if (isActive) (1.25f - ledPulse).coerceIn(0.35f, 1f) else 0.9f)
                },
                radius = 4.dp.toPx(),
                center = Offset(w - 20.dp.toPx(), ledY)
            )

            // 5. Recessed Horizontal Carriage Rail & Output Slot
            val slotLeft = 22.dp.toPx()
            val slotWidth = w - 44.dp.toPx()
            val railTop = bodyTop + 42.dp.toPx()
            drawRoundRect(
                color = PrinterSlotDark,
                topLeft = Offset(slotLeft, railTop),
                size = Size(slotWidth, 16.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )

            // 6. Animated Golden Print-Head Carriage
            val headW = 24.dp.toPx()
            val travel = (slotWidth - headW - 8.dp.toPx()).coerceAtLeast(1f)
            val headX = slotLeft + 4.dp.toPx() + travel * carriagePosition
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(PrinterGoldBright, PrinterGoldAccent),
                    startY = railTop + 2.dp.toPx(),
                    endY = railTop + 14.dp.toPx()
                ),
                topLeft = Offset(headX, railTop + 2.dp.toPx()),
                size = Size(headW, 12.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )

            // 7. Paper Exit Slot Lip
            drawRoundRect(
                color = PrinterSlotDark,
                topLeft = Offset(slotLeft + 6.dp.toPx(), bodyTop + 66.dp.toPx()),
                size = Size(slotWidth - 12.dp.toPx(), 8.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
        }

        // Layer 2: Crisp "EASY PRINT PRO" Label on the dark printer faceplate
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 18.dp, top = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isCompleted -> Icons.Rounded.CheckCircle
                        isFailed -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.Print
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = "EASY PRINT PRO",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = Color.White
            )
        }

        // Layer 3: Real Emerging Photo / PDF Document Thumbnail sliding out of the slot!
        val fullSheetHeight = 104.dp
        val visibleSheetHeight = (fullSheetHeight.value * paperFeedFraction).coerceIn(22f, fullSheetHeight.value).dp

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 96.dp)
                .width(136.dp)
                .height(visibleSheetHeight)
                .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(Color.White)
                .border(
                    width = 1.5.dp,
                    color = Color.White.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
                )
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Live printing document preview",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.BottomCenter,
                    colorFilter = if (isGrayscale) grayscaleFilter else null,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Crisp fallback white printed page silhouette when no bitmap is decoded
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF1E293B).copy(alpha = 0.7f))
                    )
                    repeat(5) { idx ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (idx == 4) 0.65f else 0.92f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF94A3B8).copy(alpha = 0.55f))
                        )
                    }
                }
            }
        }
    }
}

private fun loadPrintPreviewThumbnail(filePath: String, mimeType: String): Bitmap? {
    val file = File(filePath)
    if (!file.exists() || file.length() <= 0L) return null
    val isPdf = mimeType.contains("pdf", ignoreCase = true) ||
        file.extension.equals("pdf", ignoreCase = true)

    return runCatching {
        if (isPdf) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return@runCatching null
                    renderer.openPage(0).use { page ->
                        val targetW = 360
                        val scale = targetW.toFloat() / page.width.coerceAtLeast(1)
                        val targetH = (page.height * scale).toInt().coerceIn(200, 560)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        AndroidCanvas(bmp).drawColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while ((bounds.outWidth / sample) > 480 || (bounds.outHeight / sample) > 480) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }
    }.getOrNull()
}
