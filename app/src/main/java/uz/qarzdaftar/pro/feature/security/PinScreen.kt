package uz.qarzdaftar.pro.feature.security

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uz.qarzdaftar.pro.design.Navy
import uz.qarzdaftar.pro.design.NavyLight
import java.time.LocalTime
import kotlin.math.roundToInt

const val PIN_LENGTH = 4

private val Ink = Color.White
private val InkDim = Color.White.copy(alpha = 0.7f)
private val KeyBg = Color.White.copy(alpha = 0.10f)
private val KeyBorder = Color.White.copy(alpha = 0.16f)
private val ErrorTint = Color(0xFFFF8A80)
private val OkTint = Color(0xFF81C784)

fun greeting(now: LocalTime = LocalTime.now()): String = when (now.hour) {
    in 5..10 -> "Xayrli tong"
    in 11..16 -> "Xayrli kun"
    in 17..21 -> "Xayrli kech"
    else -> "Xayrli tun"
}

/** Kirish ekranining fon gradiyenti (to'q ko'k). */
val PinBackground = Brush.verticalGradient(listOf(Color(0xFF061A33), Navy, NavyLight))

/**
 * Professional PIN ekrani: logotip, salomlashish, animatsiyali nuqtalar, xato bo'lsa silkinish va vibratsiya,
 * katta raqamli klaviatura, barmoq izi tugmasi va bloklash taymeri.
 *
 * @param errorSignal har o'zgarganda nuqtalar silkinadi va tozalanadi.
 * @param successSignal true bo'lsa nuqtalar yashil rangga o'tadi.
 */
@Composable
fun PinScreen(
    title: String,
    subtitle: String?,
    errorText: String?,
    errorSignal: Int,
    successSignal: Boolean = false,
    lockedSeconds: Int = 0,
    header: (@Composable () -> Unit)? = null,
    showBiometric: Boolean = false,
    onBiometric: () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    onComplete: (String) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    val enabled = lockedSeconds <= 0 && !successSignal

    LaunchedEffect(errorSignal) {
        if (errorSignal == 0) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        for (x in listOf(-18f, 16f, -12f, 9f, -5f, 0f)) shake.animateTo(x, tween(45))
        delay(120)
        pin = ""
    }

    fun press(d: String) {
        if (!enabled || pin.length >= PIN_LENGTH) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pin += d
        if (pin.length == PIN_LENGTH) onComplete(pin)
    }

    // Quyuq fonda tizim paneli ikonkalari oq bo'lsin
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val window = (view.context.findActivity())?.window
        val ctrl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val prevStatus = ctrl?.isAppearanceLightStatusBars
        val prevNav = ctrl?.isAppearanceLightNavigationBars
        ctrl?.isAppearanceLightStatusBars = false
        ctrl?.isAppearanceLightNavigationBars = false
        onDispose {
            if (prevStatus != null) ctrl?.isAppearanceLightStatusBars = prevStatus
            if (prevNav != null) ctrl?.isAppearanceLightNavigationBars = prevNav
        }
    }

    Box(Modifier.fillMaxSize().background(PinBackground)) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth()) {
                Spacer(Modifier.height(24.dp))
                if (header != null) header() else if (lockedSeconds > 0) AppEmblem(Icons.Outlined.LockClock) else AppLogo()
                Spacer(Modifier.height(22.dp))
                Text(title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (subtitle != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(subtitle, color = InkDim, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(28.dp))
                Row(
                    Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    repeat(PIN_LENGTH) { i ->
                        PinDot(filled = i < pin.length, error = errorText != null && pin.isEmpty() && errorSignal > 0, success = successSignal)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
                    val msg = when {
                        lockedSeconds > 0 -> "Ko'p xato urinish. $lockedSeconds soniyadan keyin qayta urinib ko'ring"
                        else -> errorText
                    }
                    if (msg != null) Text(msg, color = ErrorTint, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { d -> DigitKey(d, enabled) { press(d) } }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (showBiometric) IconKey(Icons.Filled.Fingerprint, "Barmoq izi", enabled, onBiometric) else Spacer(Modifier.size(78.dp))
                    DigitKey("0", enabled) { press("0") }
                    IconKey(Icons.AutoMirrored.Outlined.Backspace, "O'chirish", enabled && pin.isNotEmpty()) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pin = pin.dropLast(1)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) { footer?.invoke() }
            }
        }
    }
}

/** Ilova logotipi (ikonka bilan bir xil). */
@Composable
fun AppLogo(size: androidx.compose.ui.unit.Dp = 96.dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF0B1630), Color(0xFF1B2B55))))
            .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.18f)), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(uz.qarzdaftar.pro.R.drawable.ic_launcher_foreground), null,
            modifier = Modifier.size(size * 1.5f),
        )
    }
}

@Composable
fun AppEmblem(icon: ImageVector) {
    Box(
        Modifier.size(84.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF4FC3F7), Color(0xFF0277BD))))
            .border(BorderStroke(3.dp, Color.White.copy(alpha = 0.25f)), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
}

@Composable
private fun PinDot(filled: Boolean, error: Boolean, success: Boolean) {
    val scale by animateFloatAsState(if (filled) 1f else 0.75f, spring(Spring.DampingRatioMediumBouncy), label = "dot")
    val color by animateColorAsState(
        when {
            success -> OkTint
            error -> ErrorTint
            filled -> Ink
            else -> Color.Transparent
        }, label = "dotColor",
    )
    val border = if (error) ErrorTint else if (success) OkTint else Ink.copy(alpha = 0.6f)
    Box(
        Modifier.size(18.dp).scale(scale).clip(CircleShape).background(color).border(2.dp, border, CircleShape)
    )
}

@Composable
private fun DigitKey(digit: String, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "key")
    Box(
        Modifier.size(78.dp).scale(scale).clip(CircleShape).background(if (pressed) Color.White.copy(alpha = 0.22f) else KeyBg)
            .border(1.dp, KeyBorder, CircleShape)
            .clickable(interactionSource = source, indication = ripple(color = Color.White), enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(digit, color = if (enabled) Ink else InkDim.copy(alpha = 0.4f), fontSize = 30.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
private fun IconKey(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(78.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) Ink else InkDim.copy(alpha = 0.35f), modifier = Modifier.size(30.dp)) }
}

/** Oq matnli tugma (gradient fonda). */
@Composable
fun PinTextButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = InkDim, fontSize = 14.sp) }
}

fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}
