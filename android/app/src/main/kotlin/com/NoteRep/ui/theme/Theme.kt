package com.NoteRep.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.NoteRep.R

val Cream = Color(0xFFFFF8E7)
val Ink = Color(0xFF14213D)
val Navy = Color(0xFF1D3557)
val RuleBlue = Color(0xFF7A8CA8)
val ChangedBackground = Color(0xFFFFE8CC)
val ChangedText = Color(0xFF8A2E00)

@OptIn(ExperimentalTextApi::class)
private fun lexend(weight: Int) = Font(
    R.font.lexend,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Lexend = FontFamily(lexend(400), lexend(500), lexend(600), lexend(700))

private val colors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Ink,
    secondary = Color(0xFF2D6A4F),
    onSecondary = Color.White,
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF3EAD2),
    onSurfaceVariant = Ink,
    error = Color(0xFF9B1C1C),
    outline = Color(0xFF5C677D),
)

private fun typography(): Typography {
    val base = Typography()
    return Typography(
        headlineLarge = base.headlineLarge.copy(fontFamily = Lexend, fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.copy(fontFamily = Lexend, fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontFamily = Lexend, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontFamily = Lexend),
        titleMedium = base.titleMedium.copy(fontFamily = Lexend, fontSize = 18.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = Lexend, fontSize = 18.sp, lineHeight = 28.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = Lexend, fontSize = 16.sp, lineHeight = 24.sp),
        bodySmall = base.bodySmall.copy(fontFamily = Lexend, fontSize = 14.sp),
        labelLarge = base.labelLarge.copy(fontFamily = Lexend, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = Lexend, fontSize = 14.sp),
    )
}

@Composable
fun NoteRepTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography(), content = content)
}
