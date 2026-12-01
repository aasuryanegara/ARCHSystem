package id.arch.system

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {
    private val unlocked = mutableStateOf(true)
    private var prompting = false
    private lateinit var app: AppState

    private fun lockOn() = getSharedPreferences("settings", MODE_PRIVATE).getBoolean("lock", false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HostKeys.init(this)
        app = AppState(applicationContext)
        unlocked.value = !lockOn()
        setContent {
            ArchTheme {
                if (unlocked.value) {
                    var lock by remember { mutableStateOf(lockOn()) }
                    ArchApp(app, lock) { v ->
                        lock = v
                        getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("lock", v).apply()
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("▲ ARCH SYSTEM", color = Lime, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { prompt() }) { Text("Buka kunci") }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!unlocked.value) prompt()
    }

    override fun onStop() {
        super.onStop()
        if (lockOn() && !prompting) unlocked.value = false
    }

    private fun prompt() {
        if (prompting) return
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            unlocked.value = true; return
        }
        prompting = true
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("ARCH System").setSubtitle("Buka kunci aplikasi")
            .setAllowedAuthenticators(auth).build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false; unlocked.value = true
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { prompting = false }
            }).authenticate(info)
    }
}

@Composable
fun ArchApp(app: AppState, lock: Boolean, onLock: (Boolean) -> Unit) {
    val tabs = listOf("▣" to "Servers", "›_" to "Terminal", "▤" to "Files", "◎" to "Browser")
    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                tabs.forEachIndexed { i, (g, t) ->
                    NavigationBarItem(
                        selected = app.tab == i, onClick = { app.tab = i },
                        icon = { Text(g) }, label = { Text(t) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Lime, selectedTextColor = Lime, indicatorColor = Border)
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (app.tab) {
                0 -> ServersScreen(app, lock, onLock)
                1 -> TerminalScreen(app)
                2 -> FilesScreen(app.selected)
                3 -> BrowserScreen(app)
            }
        }
    }
}
