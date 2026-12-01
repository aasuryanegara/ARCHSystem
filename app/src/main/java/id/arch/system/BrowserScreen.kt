package id.arch.system

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(app: AppState) {
    val ctx = LocalContext.current
    val server = app.selected
    val host = server?.host ?: ""
    val b = app.browser
    LaunchedEffect(server?.id) { if (b.tabs.isEmpty() && host.isNotEmpty()) b.open("http://$host") }
    val tab = b.tabs.getOrNull(b.active)
    val prefs = remember { ctx.getSharedPreferences("browser", Context.MODE_PRIVATE) }
    var bookmarks by remember { mutableStateOf(prefs.getStringSet("bm", emptySet())!!.toSet()) }
    var bmMenu by remember { mutableStateOf(false) }
    var address by remember(tab?.id) { mutableStateOf(tab?.url ?: "") }

    fun go(raw: String) {
        val u = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "http://$raw"
        tab?.let { it.url = u; address = u; it.web?.loadUrl(u) }
    }

    BackHandler(enabled = tab?.web?.canGoBack() == true) { tab?.web?.goBack() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Panel), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                b.tabs.forEachIndexed { i, t ->
                    TextButton(onClick = { b.active = i }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(t.title.take(14), color = if (i == b.active) Lime else Color.Gray)
                    }
                    TextButton(onClick = { b.close(i) }, contentPadding = PaddingValues(0.dp)) { Text("×", color = Danger) }
                }
            }
            TextButton(onClick = { b.open("http://$host") }) { Text("+ Tab", color = Lime) }
            TextButton(onClick = { b.clearAll() }) { Text("🗑") }
        }
        if (tab == null) { Box(Modifier.fillMaxSize().padding(16.dp)) { Text("Pilih server atau tekan + Tab.") }; return }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { tab.web?.goBack() }, contentPadding = PaddingValues(4.dp)) { Text("◀") }
            OutlinedTextField(address, { address = it }, Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go(address) }),
                leadingIcon = { Text("🔒") })
            TextButton(onClick = { tab.web?.reload() }, contentPadding = PaddingValues(4.dp)) { Text("⟳") }
            Box {
                TextButton(onClick = { bmMenu = true }, contentPadding = PaddingValues(4.dp)) { Text("★") }
                DropdownMenu(expanded = bmMenu, onDismissRequest = { bmMenu = false }) {
                    DropdownMenuItem(text = { Text("+ Simpan halaman ini", color = Lime) }, onClick = {
                        bmMenu = false; bookmarks = bookmarks + tab.url
                        prefs.edit().putStringSet("bm", bookmarks).apply()
                    })
                    bookmarks.forEach { u ->
                        DropdownMenuItem(text = { Text(u) }, onClick = { bmMenu = false; go(u) })
                    }
                    if (bookmarks.isNotEmpty()) DropdownMenuItem(text = { Text("Hapus semua bookmark", color = Danger) }, onClick = {
                        bmMenu = false; bookmarks = emptySet(); prefs.edit().remove("bm").apply()
                    })
                }
            }
            TextButton(onClick = {
                tab.desktop = !tab.desktop
                tab.web?.let { w ->
                    w.settings.userAgentString = if (tab.desktop) DESKTOP_UA else WebSettings.getDefaultUserAgent(ctx)
                    w.settings.useWideViewPort = tab.desktop
                    w.reload()
                }
            }, contentPadding = PaddingValues(4.dp)) { Text("🖥", color = if (tab.desktop) Lime else Color.Gray) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (server?.webPorts ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { p ->
                AssistChip(onClick = { go("$host:$p") }, label = { Text(p) })
            }
        }
        key(tab.id) {
            AndroidView(modifier = Modifier.weight(1f).fillMaxWidth(), factory = { c ->
                tab.web ?: WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.saveFormData = false
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(v: WebView, u: String) {
                            tab.url = u; tab.title = v.title ?: u; address = u
                        }
                    }
                    webChromeClient = WebChromeClient()
                    tab.web = this
                    loadUrl(tab.url)
                }
            })
        }
    }
}
