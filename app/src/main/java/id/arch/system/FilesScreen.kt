package id.arch.system

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun human(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "${b / 1024} KB"
    b < 1024L * 1024 * 1024 -> "${b / 1024 / 1024} MB"
    else -> "%.1f GB".format(b / 1024.0 / 1024 / 1024)
}

private class CountOut(private val o: OutputStream, private val cb: (Long) -> Unit) : OutputStream() {
    private var n = 0L
    private var last = 0L
    override fun write(b: Int) { o.write(b); n++ }
    override fun write(b: ByteArray, off: Int, len: Int) {
        o.write(b, off, len); n += len
        if (n - last > 262144) { last = n; cb(n) }
    }
    override fun flush() = o.flush()
    override fun close() = o.close()
}

private class CountIn(private val i: InputStream, private val cb: (Long) -> Unit) : InputStream() {
    private var n = 0L
    private var last = 0L
    override fun read(): Int { val r = i.read(); if (r >= 0) n++; return r }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val r = i.read(b, off, len)
        if (r > 0) { n += r; if (n - last > 262144) { last = n; cb(n) } }
        return r
    }
    override fun close() = i.close()
}

@Composable
fun FilesScreen(server: Server?) {
    if (server == null) { Box(Modifier.fillMaxSize().padding(16.dp)) { Text("Pilih server di tab Servers.") }; return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var proto by remember(server.id) { mutableStateOf("SFTP") }
    val backend = remember(server, proto) { if (proto == "SFTP") SftpBackend(server) else SmbBackend(server) }
    var path by remember(backend) { mutableStateOf("") }
    var entries by remember(backend) { mutableStateOf<List<Entry>>(emptyList()) }
    var status by remember(backend) { mutableStateOf("Menghubungkan...") }
    var query by remember(backend) { mutableStateOf("") }
    var sort by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Entry?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var mkdir by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Entry?>(null) }
    var deleteTarget by remember { mutableStateOf<Entry?>(null) }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    fun join(n: String) = if (path.endsWith("/")) path + n else "$path/$n"

    fun load(p: String) {
        scope.launch {
            status = "Memuat..."
            try {
                val l = withContext(Dispatchers.IO) { backend.list(p) }
                entries = l; path = p; status = "${l.size} item"
            } catch (e: Exception) { status = "Error: ${e.message}" }
        }
    }

    LaunchedEffect(backend) {
        try {
            val h = withContext(Dispatchers.IO) { backend.open(); backend.home() }
            load(h)
        } catch (e: Exception) { status = "Gagal konek: ${e.message}" }
    }
    DisposableEffect(backend) { onDispose { Thread { backend.close() }.start() } }

    val download = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val e = pending; pending = null
        if (uri != null && e != null) scope.launch {
            status = "Mengunduh ${e.name}..."
            try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)!!.use { os ->
                        backend.download(join(e.name), CountOut(os) { n -> status = "Mengunduh ${e.name}: ${human(n)}" })
                    }
                }
                status = "Selesai unduh: ${e.name}"
            } catch (ex: Exception) { status = "Error unduh: ${ex.message}" }
        }
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                for ((idx, uri) in uris.withIndex()) {
                    val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (c.moveToFirst() && i >= 0) c.getString(i) else null
                    } ?: "upload.bin"
                    status = "Mengunggah $name (${idx + 1}/${uris.size})..."
                    withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)!!.use { ins ->
                            backend.upload(CountIn(ins) { n -> status = "Mengunggah $name: ${human(n)}" }, join(name))
                        }
                    }
                }
                load(path)
            } catch (ex: Exception) { status = "Error unggah: ${ex.message}" }
        }
    }

    val shown = entries
        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<Entry> { it.dir }.thenComparator { a, b ->
            when (sort) { 1 -> b.size.compareTo(a.size); 2 -> b.mtime.compareTo(a.mtime)
                else -> a.name.lowercase().compareTo(b.name.lowercase()) }
        })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${server.name} ·", color = Lime)
            Spacer(Modifier.width(6.dp))
            FilterChip(selected = proto == "SFTP", onClick = { proto = "SFTP" }, label = { Text("SFTP") })
            Spacer(Modifier.width(6.dp))
            FilterChip(selected = proto == "SMB", onClick = { proto = "SMB" }, label = { Text("Samba") })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { sort = (sort + 1) % 3 }) { Text(listOf("A-Z", "Ukuran", "Tanggal")[sort]) }
        }
        Text(path, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp))
        Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Cari...") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        LazyColumn(Modifier.weight(1f)) {
            if (path.isNotEmpty() && path != "/") item {
                Text("📁 ..", Modifier.fillMaxWidth().clickable { load(path.substringBeforeLast('/').ifEmpty { "/" }) }.padding(12.dp))
            }
            items(shown, key = { it.name }) { e ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (e.dir) load(join(e.name)) else { pending = e; download.launch(e.name) }
                }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (e.dir) "📁 " else "📄 ") + e.name,
                            color = if (e.dir) Lime else MaterialTheme.colorScheme.onSurface)
                        Text((if (e.dir) "" else human(e.size) + " · ") + fmt.format(Date(e.mtime)),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        TextButton(onClick = { menuFor = e.name }) { Text("⋮") }
                        DropdownMenu(expanded = menuFor == e.name, onDismissRequest = { menuFor = null }) {
                            if (!e.dir) DropdownMenuItem(text = { Text("Unduh") },
                                onClick = { menuFor = null; pending = e; download.launch(e.name) })
                            DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { menuFor = null; renameTarget = e })
                            DropdownMenuItem(text = { Text("Hapus", color = Danger) }, onClick = { menuFor = null; deleteTarget = e })
                        }
                    }
                }
                HorizontalDivider(color = Border)
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { upload.launch(arrayOf("*/*")) }) { Text("↑ Upload") }
            OutlinedButton(onClick = { mkdir = true }) { Text("+ Folder") }
            OutlinedButton(onClick = { load(path) }) { Text("⟳") }
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch { try { block(); load(path) } catch (ex: Exception) { status = "Error: ${ex.message}" } }
    }

    if (mkdir) {
        var n by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { mkdir = false }, containerColor = Panel, title = { Text("Folder baru") },
            text = { OutlinedTextField(n, { n = it }, singleLine = true) },
            confirmButton = { Button(onClick = {
                mkdir = false; val name = n
                if (name.isNotBlank()) act { withContext(Dispatchers.IO) { backend.mkdir(join(name)) } }
            }) { Text("Buat") } },
            dismissButton = { TextButton(onClick = { mkdir = false }) { Text("Batal") } })
    }
    renameTarget?.let { e ->
        var n by remember(e) { mutableStateOf(e.name) }
        AlertDialog(onDismissRequest = { renameTarget = null }, containerColor = Panel, title = { Text("Ganti nama") },
            text = { OutlinedTextField(n, { n = it }, singleLine = true) },
            confirmButton = { Button(onClick = {
                renameTarget = null; val name = n
                if (name.isNotBlank() && name != e.name)
                    act { withContext(Dispatchers.IO) { backend.rename(join(e.name), join(name), e.dir) } }
            }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } })
    }
    deleteTarget?.let { e ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, containerColor = Panel,
            title = { Text("Hapus ${e.name}?") },
            text = { Text(if (e.dir) "Folder harus kosong." else "File akan dihapus permanen dari server.") },
            confirmButton = { Button(onClick = {
                deleteTarget = null
                act { withContext(Dispatchers.IO) { backend.delete(join(e.name), e.dir) } }
            }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } })
    }
}
