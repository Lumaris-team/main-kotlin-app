package com.lumaris.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumaris.app.core.ApiClient
import com.lumaris.app.core.LocalAppTheme
import com.lumaris.app.core.Row
import com.lumaris.app.core.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/// Outils — mirrors ToolsView.swift: calculatrice + convertisseur.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(api: ApiClient) {
    var section by remember { mutableStateOf(0) }
    ThemedBackground {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Outils", fontWeight = FontWeight.Bold, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            containerColor = Color.Transparent,
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                PillPicker(listOf("Calculatrice", "Convertisseur", "Traducteur"), section, { section = it }, Modifier.padding(horizontal = 16.dp).padding(vertical = 10.dp))
                when (section) {
                    0 -> CalculatorPane(api)
                    1 -> ConverterPane(api)
                    else -> TranslatorPane(api)
                }
            }
        }
    }
}

// MARK: - Calculatrice

@Composable
private fun CalculatorPane(api: ApiClient) {
    val theme = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var expression by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(listOf<Row>()) }

    val keys = listOf(
        listOf("C", "⌫", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("0", ".", "(", ")"),
        listOf("=", "±", "π", "√"),
    )

    LaunchedEffect(Unit) {
        history = runCatching { api.calcHistory() }.getOrDefault(emptyList())
    }

    fun keyColor(k: String) = when {
        k == "=" -> theme.accent
        k in listOf("÷", "×", "−", "+", "%") -> Color.White.copy(alpha = 0.2f)
        else -> Color.White.copy(alpha = 0.1f)
    }
    fun keyFg(k: String) = when {
        k == "=" -> Color.White
        k in listOf("C", "⌫") -> Color(0xFFEF5350)
        else -> Color.White
    }

    fun evaluate() {
        var expr = expression
            .replace("×", "*").replace("÷", "/").replace("−", "-")
            .replace("π", "3.141592653589793")
            .replace("√(", "sqrt(")
        if (expr.isEmpty()) return
        val sanitized = expr.replace(" ", "")
        if (!sanitized.matches(Regex("^[0-9+\\-*/().a-z%]+$"))) return
        val result = try { evalExpr(sanitized) } catch (e: Exception) { null }
        val value = result ?: return
        if (!value.isFinite()) return
        val text = if (value == value.toLong().toDouble() && abs(value) < 1e15)
            value.toLong().toString() else "%.10g".format(value)
        val calc = expression
        expression = text
        val entry = buildJsonObject {
            put("calculation", calc); put("result", text)
            put("timestamp", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date()))
        }
        history = listOf(entry) + history
        scope.launch { runCatching { api.calcHistoryAdd(calc, text) } }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Display
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                expression.ifEmpty { "0" },
                fontSize = 40.sp, fontWeight = FontWeight.Light,
                color = Color.White, maxLines = 1, textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
            history.firstOrNull()?.let { last ->
                Text(
                    "= ${last.str("result")}  •  ${last.str("calculation")}",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                )
            }
        }

        // Keypad
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(keyColor(k))
                                .clickable {
                                    when (k) {
                                        "C" -> expression = ""
                                        "⌫" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
                                        "±" -> expression = if (expression.startsWith("-")) expression.drop(1) else "-$expression"
                                        "π" -> expression += "π"
                                        "√" -> expression += "√("
                                        "=" -> evaluate()
                                        else -> expression += k
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(k, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = keyFg(k))
                        }
                    }
                }
            }
        }

        // History
        if (history.isNotEmpty()) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(history.take(30)) { _, h ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { expression = h.str("result") }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(h.str("calculation"), fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1, modifier = Modifier.weight(1f))
                        Text("= ${h.str("result")}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }
    }
}

/// Minimal arithmetic evaluator: + − * / % parentheses, functions sqrt/abs,
/// constants pi. Returns null on any parse failure.
private fun evalExpr(expr: String): Double? {
    val tokens = mutableListOf<String>()
    var i = 0
    while (i < expr.length) {
        val c = expr[i]
        when {
            c.isDigit() || c == '.' -> {
                var j = i
                while (j < expr.length && (expr[j].isDigit() || expr[j] == '.')) j++
                tokens += expr.substring(i, j); i = j
            }
            c in "+-*/%^()," -> { tokens += c.toString(); i++ }
            expr.startsWith("sqrt", i) -> { tokens += "sqrt"; i += 4 }
            expr.startsWith("abs", i) -> { tokens += "abs"; i += 3 }
            expr.startsWith("pi", i) -> { tokens += "pi"; i += 2 }
            c.isLetter() -> return null
            else -> return null
        }
    }
    var pos = 0
    fun peek() = tokens.getOrNull(pos)
    fun next() = tokens.getOrNull(pos++)

    fun parseExpr(): Double? {
        var v = parseTerm() ?: return null
        while (peek() == "+" || peek() == "-") {
            val op = next()!!
            val r = parseTerm() ?: return null
            v = if (op == "+") v + r else v - r
        }
        return v
    }
    fun parseTerm(): Double? {
        var v = parseFactor() ?: return null
        while (peek() == "*" || peek() == "/" || peek() == "%") {
            val op = next()!!
            val r = parseFactor() ?: return null
            v = when (op) { "*" -> v * r; "/" -> if (r == 0.0) return null else v / r; else -> v % r }
        }
        return v
    }
    fun parseFactor(): Double? {
        val t = peek()
        return when {
            t == "-" -> { next(); parseFactor()?.let { -it } }
            t == "+" -> { next(); parseFactor() }
            t == "(" -> { next(); val v = parseExpr() ?: return null; if (next() != ")") return null; v }
            t == "sqrt" -> { next(); if (next() != "(") return null; val v = parseExpr() ?: return null; if (next() != ")") return null; kotlin.math.sqrt(v) }
            t == "abs" -> { next(); if (next() != "(") return null; val v = parseExpr() ?: return null; if (next() != ")") return null; abs(v) }
            t == "pi" -> { next(); Math.PI }
            t != null && t[0].isDigit() -> next()!!.toDoubleOrNull()
            else -> null
        }
    }
    val result = parseExpr() ?: return null
    return if (pos == tokens.size) result else null
}

// MARK: - Convertisseur

private val convTypes = listOf("length" to "Longueur", "volume" to "Volume", "capacity" to "Capacité", "currency" to "Devise")
private val convUnits = mapOf(
    "length" to listOf("meter" to "m", "kilometer" to "km", "centimeter" to "cm", "millimeter" to "mm", "micrometer" to "µm", "inch" to "in", "foot" to "ft", "yard" to "yd", "mile" to "mi", "nautical-mile" to "nmi", "light-year" to "al", "parsec" to "pc"),
    "volume" to listOf("liter" to "L", "milliliter" to "mL", "cubic-meter" to "m³", "cubic-centimeter" to "cm³", "gallon-us" to "gal US", "gallon-uk" to "gal UK", "pint-us" to "pt US", "quart-us" to "qt US", "cup-us" to "cup US", "tablespoon-us" to "c. à s.", "teaspoon-us" to "c. à c.", "fluid-ounce-us" to "fl oz US", "barrel" to "baril"),
    "capacity" to listOf("liter" to "L", "milliliter" to "mL", "cubic-meter" to "m³", "gallon-us" to "gal US", "gallon-uk" to "gal UK", "pint-us" to "pt US", "quart-us" to "qt US", "cup-us" to "cup US", "decaliter" to "daL", "hectoliter" to "hL", "kiloliter" to "kL", "peck" to "pichet", "bushel" to "boisseau"),
    "currency" to listOf("EUR" to "€", "USD" to "$", "GBP" to "£", "CHF" to "CHF", "JPY" to "¥", "CAD" to "CA$", "AUD" to "A$", "CNY" to "¥ CN", "INR" to "₹", "BRL" to "R$", "MXN" to "MX$", "TRY" to "₺"),
)

@Composable
private fun ConverterPane(api: ApiClient) {
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf("length") }
    var from by remember { mutableStateOf("meter") }
    var to by remember { mutableStateOf("kilometer") }
    var valueText by remember { mutableStateOf("1") }
    var result by remember { mutableStateOf<String?>(null) }
    var converting by remember { mutableStateOf(false) }

    val units = convUnits[type] ?: emptyList()

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Type", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    convTypes.forEach { (key, label) ->
                        val selected = key == type
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) LocalAppTheme.current.accent else Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    type = key
                                    val list = convUnits[key] ?: emptyList()
                                    from = list.firstOrNull()?.first ?: ""
                                    to = if (list.size > 1) list[1].first else list.firstOrNull()?.first ?: ""
                                    result = null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }
            }
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Valeur", fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent, fontSize = 13.sp)
                OutlinedTextField(valueText, { valueText = it }, label = { Text("Valeur") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                UnitDropdown("De", from, units) { from = it }
                IconButton(onClick = { val t = from; from = to; to = t; result = null }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.6f))
                }
                UnitDropdown("Vers", to, units) { to = it }
                Button(
                    onClick = {
                        val v = valueText.replace(",", ".").toDoubleOrNull() ?: return@Button
                        converting = true
                        scope.launch {
                            result = runCatching { api.convert(type, v, from, to) }.getOrNull()
                            converting = false
                        }
                    },
                    enabled = !converting && valueText.replace(",", ".").toDoubleOrNull() != null && from.isNotEmpty() && to.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppTheme.current.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (converting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("Convertir")
                }
                result?.let {
                    Text("= $it", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LocalAppTheme.current.accent)
                }
            }
        }
    }
}

@Composable
private fun UnitDropdown(label: String, value: String, units: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val display = units.firstOrNull { it.first == value }?.let { "${it.second} (${it.first})" } ?: "—"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = display, onValueChange = {}, readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        androidx.compose.material3.ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            units.forEach { (id, sym) ->
                DropdownMenuItem(text = { Text("$sym ($id)") }, onClick = { onSelect(id); expanded = false })
            }
        }
    }
}

