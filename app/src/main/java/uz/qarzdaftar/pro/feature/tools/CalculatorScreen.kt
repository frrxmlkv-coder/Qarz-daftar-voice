package uz.qarzdaftar.pro.feature.tools

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import uz.qarzdaftar.pro.core.Calc
import uz.qarzdaftar.pro.design.AppColors
import uz.qarzdaftar.pro.design.ScreenScaffold
import uz.qarzdaftar.pro.navigation.Routes
import java.math.BigDecimal
import java.math.RoundingMode

private enum class KeyKind { DIGIT, OP, FUNC, EQUALS }

private data class Key(val label: String, val kind: KeyKind, val input: String = label)

private val keys = listOf(
    listOf(Key("C", KeyKind.FUNC), Key("( )", KeyKind.FUNC, "()"), Key("%", KeyKind.OP), Key("÷", KeyKind.OP)),
    listOf(Key("7", KeyKind.DIGIT), Key("8", KeyKind.DIGIT), Key("9", KeyKind.DIGIT), Key("×", KeyKind.OP)),
    listOf(Key("4", KeyKind.DIGIT), Key("5", KeyKind.DIGIT), Key("6", KeyKind.DIGIT), Key("−", KeyKind.OP)),
    listOf(Key("1", KeyKind.DIGIT), Key("2", KeyKind.DIGIT), Key("3", KeyKind.DIGIT), Key("+", KeyKind.OP)),
    listOf(Key("000", KeyKind.DIGIT), Key("0", KeyKind.DIGIT), Key(",", KeyKind.DIGIT), Key("=", KeyKind.EQUALS)),
)

@Composable
fun CalculatorScreen(nav: NavHostController) {
    val ratesVm: RatesViewModel = hiltViewModel()
    val rates by ratesVm.state.collectAsStateWithLifecycle()
    var expr by rememberSaveable { mutableStateOf("") }
    var justEvaluated by rememberSaveable { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    val haptics = LocalHapticFeedback.current
    val fin = AppColors.finance

    val live: BigDecimal? = runCatching { if (expr.isBlank()) null else Calc.eval(trimTrailingOp(expr)) }.getOrNull()
    val usd = rates.usd

    fun press(k: Key) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (k.kind) {
            KeyKind.DIGIT -> {
                if (justEvaluated) { expr = ""; justEvaluated = false }
                if (k.input == ",") {
                    val lastNum = expr.takeLastWhile { it.isDigit() || it == ',' }
                    if (lastNum.contains(',')) return
                    if (lastNum.isEmpty()) expr += "0"
                }
                expr += k.input
            }
            KeyKind.OP -> {
                justEvaluated = false
                if (expr.isEmpty() && k.input != "−") return
                expr = if (expr.isNotEmpty() && expr.last() in "+−×÷" && k.input != "%") expr.dropLast(1) + k.input else expr + k.input
            }
            KeyKind.FUNC -> when (k.input) {
                "C" -> { expr = ""; justEvaluated = false }
                "()" -> {
                    val open = expr.count { it == '(' } - expr.count { it == ')' }
                    expr += if (open > 0 && expr.isNotEmpty() && (expr.last().isDigit() || expr.last() == ')' || expr.last() == '%')) ")"
                    else if (expr.isNotEmpty() && (expr.last().isDigit() || expr.last() == ')')) "×(" else "("
                    justEvaluated = false
                }
            }
            KeyKind.EQUALS -> {
                val v = live ?: return
                history.add(0, "$expr = ${Calc.format(v)}")
                if (history.size > 20) history.removeAt(history.lastIndex)
                expr = Calc.format(v).replace(" ", "").replace("−", "−")
                justEvaluated = true
            }
        }
    }

    ScreenScaffold("Kalkulyator") { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Displey
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true), horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Bottom) {
                    history.take(4).reversed().forEach {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        prettyExpr(expr).ifEmpty { "0" }, fontSize = if (expr.length > 14) 30.sp else 42.sp, fontWeight = FontWeight.Light,
                        textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.fillMaxWidth(),
                    )
                    if (live != null && !justEvaluated) {
                        Text("= ${Calc.format(live)}", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    if (live != null && usd != null && usd.signum() > 0) {
                        val inUsd = live.divide(usd, 2, RoundingMode.HALF_UP)
                        Text("≈ \$ ${Calc.format(inUsd)}  (1 \$ = ${Calc.format(usd)} so'm)", fontSize = 13.sp, color = fin.positive)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val amount = live?.setScale(0, RoundingMode.HALF_UP)?.toLong()
                        FilledTonalButton(
                            onClick = { if (live != null && usd != null) { expr = Calc.format(live.multiply(usd).setScale(0, RoundingMode.HALF_UP)).replace(" ", ""); justEvaluated = true } },
                            enabled = live != null && usd != null, modifier = Modifier.weight(1f),
                        ) { Icon(Icons.Default.AttachMoney, null); Text("\$ → so'm", fontSize = 13.sp) }
                        FilledTonalButton(
                            onClick = { if (amount != null && amount > 0) nav.navigate(Routes.newDebt(amount = amount)) },
                            enabled = amount != null && amount > 0, modifier = Modifier.weight(1.2f),
                        ) { Icon(Icons.Default.PostAdd, null); Text(" Qarz yozish", fontSize = 13.sp) }
                        Box(
                            Modifier.clip(MaterialTheme.shapes.medium).clickable(enabled = expr.isNotEmpty()) {
                                expr = expr.dropLast(1); justEvaluated = false
                            }.padding(12.dp),
                        ) { Icon(Icons.AutoMirrored.Outlined.Backspace, "O'chirish") }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // Klaviatura
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    keys.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { k -> CalcKey(k, Modifier.weight(1f)) { press(k) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(k: Key, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, label = "key")
    val (bg, fg) = when (k.kind) {
        KeyKind.DIGIT -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface
        KeyKind.OP -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        KeyKind.FUNC -> MaterialTheme.colorScheme.surfaceVariant to (if (k.label == "C") AppColors.finance.negative else MaterialTheme.colorScheme.onSurfaceVariant)
        KeyKind.EQUALS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    }
    Box(
        modifier.aspectRatio(1.35f).scale(scale).clip(MaterialTheme.shapes.large).background(bg)
            .clickable(interactionSource = src, indication = androidx.compose.material3.ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(k.label, fontSize = if (k.label.length > 2) 20.sp else 26.sp, color = fg,
            fontWeight = if (k.kind == KeyKind.DIGIT) FontWeight.Normal else FontWeight.SemiBold)
    }
}

/** Ifoda oxiridagi operatorni olib tashlaydi (jonli natija uchun). */
private fun trimTrailingOp(e: String): String {
    var s = e
    while (s.isNotEmpty() && s.last() in "+−×÷(") s = s.dropLast(1)
    val open = s.count { it == '(' } - s.count { it == ')' }
    return s + ")".repeat(open.coerceAtLeast(0))
}

/** Sonlarni guruhlab ko'rsatish: 1250000 → 1 250 000. */
private fun prettyExpr(e: String): String = Regex("\\d+").replace(e) { m ->
    val start = m.range.first
    // kasr qismini guruhlamaymiz
    if (start > 0 && e[start - 1] == ',') m.value else m.value.reversed().chunked(3).joinToString(" ").reversed()
}

