package mx.edu.utpuebla.sidii.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Guinda institucional de la UTP y grises neutros como en la PWA. */
private val Guinda = Color(0xFF6B1D34)
private val GuindaClaro = Color(0xFFE8B4C3)

private val Claro = lightColorScheme(
    primary = Guinda,
    onPrimary = Color.White,
    secondary = Color(0xFF71717A),
    background = Color(0xFFF4F4F5),
    surface = Color.White,
    onSurface = Color(0xFF18181B),
    outline = Color(0xFFD4D4D8),
)

private val Oscuro = darkColorScheme(
    primary = GuindaClaro,
    onPrimary = Color(0xFF3A0C1A),
    secondary = Color(0xFFA1A1AA),
    background = Color(0xFF121214),
    surface = Color(0xFF1C1C1F),
    onSurface = Color(0xFFF4F4F5),
    outline = Color(0xFF3F3F46),
)

@Composable
fun TemaSidii(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Oscuro else Claro, content = contenido)
}
