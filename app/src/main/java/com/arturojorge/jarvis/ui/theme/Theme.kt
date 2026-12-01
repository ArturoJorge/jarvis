package com.arturojorge.jarvis.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.arturojorge.jarvis.R
import com.arturojorge.jarvis.settings.ThemeChoice
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun instrument(weight: FontWeight) =
    Font(R.font.instrument_sans, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Instrument = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map(::instrument))

// Cifras tabulares: las horas quedan alineadas en listas y gráficos.
private fun TextStyle.jarvis() = copy(fontFamily = Instrument, fontFeatureSettings = "tnum")

private val JarvisTypography = Typography().run {
    copy(
        displayLarge = displayLarge.jarvis(), displayMedium = displayMedium.jarvis(), displaySmall = displaySmall.jarvis(),
        headlineLarge = headlineLarge.jarvis(), headlineMedium = headlineMedium.jarvis(), headlineSmall = headlineSmall.jarvis(),
        titleLarge = titleLarge.jarvis(), titleMedium = titleMedium.jarvis(), titleSmall = titleSmall.jarvis(),
        bodyLarge = bodyLarge.jarvis(), bodyMedium = bodyMedium.jarvis(), bodySmall = bodySmall.jarvis(),
        labelLarge = labelLarge.jarvis(), labelMedium = labelMedium.jarvis(), labelSmall = labelSmall.jarvis(),
    )
}

/** Pasa los 6 roles a Material 3; los contenedores salen de mezclar superficie y acento para que no aparezcan tintes por defecto. */
private fun Palette.toScheme(): ColorScheme {
    val bg = Color(background); val sf = Color(surface); val tx = Color(text); val sec = Color(secondary)
    val ac = Color(accent); val al = Color(alert)
    val onAccent = if (dark) bg else Color.White
    val container = lerp(sf, ac, 0.18f)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        background = bg, onBackground = tx, surface = sf, onSurface = tx, onSurfaceVariant = sec,
        surfaceVariant = lerp(sf, sec, 0.12f), surfaceTint = ac,
        surfaceContainerLowest = sf, surfaceContainerLow = sf, surfaceContainer = lerp(sf, bg, 0.5f),
        surfaceContainerHigh = lerp(sf, sec, 0.06f), surfaceContainerHighest = lerp(sf, sec, 0.10f),
        primary = ac, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = tx,
        secondary = sec, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = tx,
        tertiary = ac, onTertiary = onAccent,
        error = al, onError = onAccent, errorContainer = lerp(sf, al, 0.18f), onErrorContainer = tx,
        outline = sec, outlineVariant = lerp(sf, sec, 0.3f),
    )
}

@Composable
private fun animated(target: ColorScheme): ColorScheme {
    // Al abrir no hay animación (el primer valor ya es el destino); si cambia el periodo con la app abierta, ~2 s.
    @Composable fun a(c: Color) = animateColorAsState(c, tween(2000), label = "tema").value
    return target.copy(
        background = a(target.background), onBackground = a(target.onBackground), surface = a(target.surface),
        onSurface = a(target.onSurface), onSurfaceVariant = a(target.onSurfaceVariant), surfaceVariant = a(target.surfaceVariant),
        surfaceContainerLowest = a(target.surfaceContainerLowest), surfaceContainerLow = a(target.surfaceContainerLow),
        surfaceContainer = a(target.surfaceContainer), surfaceContainerHigh = a(target.surfaceContainerHigh),
        surfaceContainerHighest = a(target.surfaceContainerHighest),
        primary = a(target.primary), onPrimary = a(target.onPrimary), primaryContainer = a(target.primaryContainer),
        secondaryContainer = a(target.secondaryContainer), error = a(target.error), onError = a(target.onError),
        outline = a(target.outline), outlineVariant = a(target.outlineVariant),
    )
}

@Composable
fun JarvisTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    var period by remember { mutableStateOf(periodAt(LocalTime.now())) }
    // Se recalcula al volver a la app y con un temporizador hasta el próximo cambio.
    LifecycleResumeEffect(Unit) { period = periodAt(LocalTime.now()); onPauseOrDispose {} }
    LaunchedEffect(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            delay(Duration.between(now, nextChange(now)).toMillis() + 1000)
            period = periodAt(LocalTime.now())
        }
    }
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when (choice) {
        ThemeChoice.SYSTEM -> if (Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            PALETTES.getValue(period).toScheme()
        }
        ThemeChoice.AUTO -> PALETTES.getValue(period).toScheme()
        else -> PALETTES.getValue(Period.valueOf(choice.name)).toScheme()
    }
    MaterialTheme(colorScheme = animated(scheme), typography = JarvisTypography, content = content)
}
