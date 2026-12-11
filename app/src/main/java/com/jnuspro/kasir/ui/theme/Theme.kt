package com.jnuspro.kasir.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jnuspro.kasir.R

// Palet sesuai prototipe: espresso + aksen merah cabai
val Espresso = Color(0xFF2A1A12)
val EspressoSoft = Color(0xFF4A3328)
val Chili = Color(0xFFE2412F)
val ChiliSoft = Color(0xFFFCE4E1)
val Cream = Color(0xFFFBF7F3)
val CardWhite = Color(0xFFFFFFFF)
val Line = Color(0xFFEDE4DC)
val Muted = Color(0xFF8A776C)
val Success = Color(0xFF2E9E5B)
val Warning = Color(0xFFE6A23C)

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(
    R.font.plus_jakarta_sans, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

@OptIn(ExperimentalTextApi::class)
val Jakarta = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))

private val base = Typography()
private fun TextStyle.j() = copy(fontFamily = Jakarta)

val KasirTypography = Typography(
    displaySmall = base.displaySmall.j().copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.j().copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.headlineSmall.j().copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.j().copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.j().copy(fontWeight = FontWeight.Bold),
    titleSmall = base.titleSmall.j().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.j(),
    bodyMedium = base.bodyMedium.j(),
    bodySmall = base.bodySmall.j(),
    labelLarge = base.labelLarge.j().copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
    labelMedium = base.labelMedium.j().copy(fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.j(),
)

private val colors = lightColorScheme(
    primary = Espresso, onPrimary = Color.White,
    primaryContainer = EspressoSoft, onPrimaryContainer = Color.White,
    secondary = Chili, onSecondary = Color.White,
    secondaryContainer = ChiliSoft, onSecondaryContainer = Espresso,
    tertiary = Success,
    background = Cream, onBackground = Espresso,
    surface = CardWhite, onSurface = Espresso,
    surfaceVariant = Color(0xFFF4EDE7), onSurfaceVariant = Muted,
    surfaceContainerLowest = CardWhite, surfaceContainerLow = Cream, surfaceContainer = Color(0xFFF7F1EC),
    surfaceContainerHigh = Color(0xFFF4EDE7), surfaceContainerHighest = Color(0xFFEFE6DE),
    outline = Color(0xFFD9CBC0), outlineVariant = Line,
    error = Chili,
)

@Composable
fun KasirTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors,
        typography = KasirTypography,
        shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp)),
        content = content,
    )
}
