package id.arch.system

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun ServersScreen(app: AppState, lock: Boolean, onLock: (Boolean) -> Unit) {
    val servers = app.servers.value
    var editing by remember { mutableStateOf<Server?>(null) }
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("▲ ARCH SYSTEM", color = Lime, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f))
                Text("🔒 ", style = MaterialTheme.typography.bodySmall)
                Switch(checked = lock, onCheckedChange = onLock)
            }
            Text("Jaringan via Tailscale. Aktifkan app Tailscale lebih dulu.",
                style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            if (servers.isEmpty()) Text("Belum ada server. Tekan + Server.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(servers, key = { it.id }) { s ->
                    Card(
                        shape = Cut, colors = CardDefaults.cardColors(containerColor = Panel),
                        border = BorderStroke(1.dp, if (s.id == app.selected?.id) Lime else Border)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("● ${s.name}", color = Lime)
                            Text("${s.user}@${s.host} · SSH :${s.port}", fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { app.open(s, 1) }, contentPadding = PaddingValues(8.dp)) { Text("Terminal") }
                                OutlinedButton(onClick = { app.open(s, 2) }, contentPadding = PaddingValues(8.dp)) { Text("Files") }
                                OutlinedButton(onClick = { app.open(s, 3) }, contentPadding = PaddingValues(8.dp)) { Text("Web") }
                            }
                            Row {
                                TextButton(onClick = { editing = s }) { Text("✎") }
                                TextButton(onClick = { HostKeys.forget(s.host, s.port) }) { Text("🔑") }
                                TextButton(onClick = { app.setServers(servers - s) }) { Text("✕", color = Danger) }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, containerColor = Lime, contentColor = Color.Black,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Text("+ Server") }
    }
    if (adding) ServerDialog(null, { adding = false }) { app.setServers(servers + it); adding = false }
    editing?.let { e ->
        ServerDialog(e, { editing = null }) { n -> app.setServers(servers.map { if (it.id == n.id) n else it }); editing = null }
    }
}

@Composable
fun ServerDialog(initial: Server?, onDismiss: () -> Unit, onSave: (Server) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 22).toString()) }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var pass by remember { mutableStateOf(initial?.password ?: "") }
    var key by remember { mutableStateOf(initial?.privateKey ?: "") }
    var web by remember { mutableStateOf(initial?.webPorts ?: "3000,8080,9000") }
    var share by remember { mutableStateOf(initial?.smbShare ?: "") }
    var suser by remember { mutableStateOf(initial?.smbUser ?: "") }
    var spass by remember { mutableStateOf(initial?.smbPass ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Panel,
        title = { Text(if (initial == null) "Tambah server" else "Edit server") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true)
                OutlinedTextField(host, { host = it }, label = { Text("Host / IP Tailscale / MagicDNS") }, singleLine = true)
                OutlinedTextField(port, { port = it }, label = { Text("Port SSH") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(user, { user = it }, label = { Text("User SSH") }, singleLine = true)
                OutlinedTextField(pass, { pass = it }, label = { Text("Password (opsional)") }, singleLine = true)
                OutlinedTextField(key, { key = it }, label = { Text("Private key PEM (opsional)") }, maxLines = 4)
                OutlinedTextField(web, { web = it }, label = { Text("Port web favorit") }, singleLine = true)
                Text("Samba (opsional)", color = Lime)
                OutlinedTextField(share, { share = it }, label = { Text("Nama share") }, singleLine = true)
                OutlinedTextField(suser, { suser = it }, label = { Text("User Samba (kosong = user SSH)") }, singleLine = true)
                OutlinedTextField(spass, { spass = it }, label = { Text("Password Samba (kosong = password SSH)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (host.isNotBlank() && user.isNotBlank()) {
                    val base = initial ?: Server(name = "", host = "", user = "")
                    onSave(base.copy(name = name.ifBlank { host }, host = host.trim(), port = port.toIntOrNull() ?: 22,
                        user = user.trim(), password = pass, privateKey = key, webPorts = web,
                        smbShare = share.trim(), smbUser = suser.trim(), smbPass = spass))
                }
            }) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
