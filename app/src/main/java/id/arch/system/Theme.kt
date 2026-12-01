package id.arch.system

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Lime = Color(0xFFC8FF00)
val Panel = Color(0xFF0D0F0A)
val Border = Color(0xFF1E2412)
val Danger = Color(0xFFFF4D4D)
val Cut = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)

@Composable
fun ArchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime, onPrimary = Color.Black, background = Color.Black,
            surface = Panel, onSurface = Color(0xFFE6F2C0), secondary = Lime,
            outline = Border, error = Danger
        ),
        content = content
    )
}
