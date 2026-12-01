package id.arch.system

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.runtime.*
import java.util.UUID

class TermSession(val server: Server) {
    val id: String = UUID.randomUUID().toString()
    val emu = Emulator(80, 24)
    val version = mutableIntStateOf(0)
    val holder = ShellHolder()
    private var started = false

    @Synchronized fun start(cols: Int, rows: Int) {
        if (started) return
        started = true
        emu.resize(cols, rows)
        emu.feed("Menghubungkan ke ${server.user}@${server.host}:${server.port} ...\r\n")
        Thread {
            try {
                holder.run(server, cols, rows) { emu.feed(it); version.intValue++ }
            } catch (e: Exception) {
                emu.feed("\r\n[error] ${e.message}\r\n"); version.intValue++
            }
        }.start()
    }

    fun resize(cols: Int, rows: Int) {
        if (cols == emu.cols && rows == emu.rows) return
        emu.resize(cols, rows); holder.resize(cols, rows); version.intValue++
    }

    fun close() = holder.close()
}

class BTab(startUrl: String) {
    val id: String = UUID.randomUUID().toString()
    var url by mutableStateOf(startUrl)
    var title by mutableStateOf("Tab")
    var desktop by mutableStateOf(false)
    var web: WebView? = null
}

class BrowserState {
    val tabs = mutableStateListOf<BTab>()
    var active by mutableIntStateOf(0)

    fun open(url: String) { tabs.add(BTab(url)); active = tabs.lastIndex }

    fun close(i: Int) {
        tabs[i].web?.let { it.clearCache(true); it.clearHistory(); it.destroy() }
        tabs.removeAt(i)
        active = active.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    }

    fun clearAll() {
        while (tabs.isNotEmpty()) close(0)
        CookieManager.getInstance().removeAllCookies(null)
    }
}

class AppState(ctx: Context) {
    private val store = ServerStore(ctx)
    val servers = mutableStateOf(store.load())
    var selected by mutableStateOf(servers.value.firstOrNull())
    var tab by mutableIntStateOf(0)
    val sessions = mutableStateListOf<TermSession>()
    var activeSession by mutableIntStateOf(0)
    val browser = BrowserState()

    fun setServers(l: List<Server>) {
        servers.value = l; store.save(l)
        val sel = selected
        if (sel != null) selected = l.firstOrNull { it.id == sel.id } ?: l.firstOrNull()
    }

    fun newSession(s: Server) { sessions.add(TermSession(s)); activeSession = sessions.lastIndex }

    fun closeSession(i: Int) {
        sessions[i].close(); sessions.removeAt(i)
        activeSession = activeSession.coerceIn(0, (sessions.size - 1).coerceAtLeast(0))
    }

    fun open(s: Server, target: Int) {
        selected = s; tab = target
        when (target) {
            1 -> { val i = sessions.indexOfFirst { it.server.id == s.id }; if (i < 0) newSession(s) else activeSession = i }
            3 -> browser.open("http://${s.host}")
        }
    }
}
