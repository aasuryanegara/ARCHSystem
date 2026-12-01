package id.arch.system

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TerminalScreen(app: AppState) {
    val sessions = app.sessions
    val active = sessions.getOrNull(app.activeSession)
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Panel), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                sessions.forEachIndexed { i, s ->
                    TextButton(onClick = { app.activeSession = i }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(s.server.name, color = if (i == app.activeSession) Lime else Color.Gray)
                    }
                    TextButton(onClick = { app.closeSession(i) }, contentPadding = PaddingValues(0.dp)) {
                        Text("×", color = Danger)
                    }
                }
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("+ Sesi", color = Lime) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    app.servers.value.forEach { sv ->
                        DropdownMenuItem(text = { Text(sv.name) }, onClick = { menu = false; app.newSession(sv) })
                    }
                }
            }
        }
        if (active == null) Box(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Tekan + Sesi, atau tombol Terminal di tab Servers.")
        } else key(active.id) { TerminalView(active) }
    }
}

@Composable
private fun TerminalView(s: TermSession) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val fontSize = 11.sp
    val lineH = 15.sp
    val charW = with(density) { fontSize.toPx() * 0.6f }
    val lineHpx = with(density) { lineH.toPx() }
    val padPx = with(density) { 8.dp.toPx() }
    var ctrl by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf(true) }
    var sentinel by remember { mutableStateOf(" ") }
    var line by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    val ver = s.version.intValue
    val text = remember(ver) { s.emu.snapshot() }

    fun send(t: String) = s.holder.send(t)
    fun sendTyped(t: String) {
        if (ctrl && t.isNotEmpty()) { send((t[0].uppercaseChar().code and 0x1f).toChar().toString()); ctrl = false }
        else send(t)
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            val cols = ((constraints.maxWidth - padPx) / charW).toInt().coerceAtLeast(20)
            val rows = ((constraints.maxHeight - padPx) / lineHpx).toInt().coerceAtLeast(5)
            LaunchedEffect(cols, rows) { s.start(cols, rows); s.resize(cols, rows) }
            LaunchedEffect(ver) { scroll.scrollTo(scroll.maxValue) }
            Box(Modifier.fillMaxSize().verticalScroll(scroll).padding(4.dp)) {
                Text(text, fontFamily = FontFamily.Monospace, fontSize = fontSize, lineHeight = lineH, softWrap = false)
            }
        }
        Row(Modifier.fillMaxWidth().background(Panel).horizontalScroll(rememberScrollState())) {
            KeyBtn("ESC") { send("\u001b") }
            KeyBtn("TAB") { send("\t") }
            KeyBtn("^C") { send("\u0003") }
            KeyBtn("^D") { send("\u0004") }
            KeyBtn("^Z") { send("\u001a") }
            TextButton(onClick = { ctrl = !ctrl }, contentPadding = PaddingValues(6.dp)) {
                Text("CTRL", fontSize = 12.sp, color = if (ctrl) Lime else Color.Gray)
            }
            KeyBtn("↑") { send("\u001b[A") }
            KeyBtn("↓") { send("\u001b[B") }
            KeyBtn("←") { send("\u001b[D") }
            KeyBtn("→") { send("\u001b[C") }
            KeyBtn("HOME") { send("\u001b[H") }
            KeyBtn("END") { send("\u001b[F") }
            KeyBtn("PGUP") { send("\u001b[5~") }
            KeyBtn("PGDN") { send("\u001b[6~") }
            KeyBtn("|") { send("|") }
            KeyBtn("~") { send("~") }
            KeyBtn("/") { send("/") }
            KeyBtn("-") { send("-") }
            KeyBtn("PASTE") {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.primaryClip?.getItemAt(0)?.text?.let { send(it.toString()) }
            }
            TextButton(onClick = { live = !live }, contentPadding = PaddingValues(6.dp)) {
                Text(if (live) "LIVE" else "LINE", fontSize = 12.sp, color = Lime)
            }
        }
        if (live) {
            OutlinedTextField(
                value = sentinel, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp), singleLine = true,
                textStyle = TextStyle(color = Color.Transparent),
                placeholder = { Text("ketik di sini (mode LIVE: langsung terkirim)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Send, autoCorrect = false),
                keyboardActions = KeyboardActions(onSend = { send("\r") }),
                onValueChange = { nv ->
                    if (nv.isEmpty()) send("\u007f") else if (nv.length > 1) sendTyped(nv.substring(1))
                    sentinel = if (sentinel == " ") "\u00A0" else " "
                }
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(line, { line = it }, modifier = Modifier.weight(1f), singleLine = true,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                    placeholder = { Text("perintah...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendTyped(line + if (ctrl) "" else "\r"); line = "" }))
                Spacer(Modifier.width(6.dp))
                Button(onClick = { sendTyped(line + if (ctrl) "" else "\r"); line = "" }) { Text("Kirim") }
            }
        }
    }
}

@Composable
private fun KeyBtn(label: String, onClick: () -> Unit) =
    TextButton(onClick = onClick, contentPadding = PaddingValues(6.dp)) { Text(label, fontSize = 12.sp) }
