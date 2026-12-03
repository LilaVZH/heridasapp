package com.heridasapp.mobile.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Coral = Color(0xFFC83347)
internal val Tinta = Color(0xFF17224F)
internal val Pizarra = Color(0xFF4D5973)
internal val Fondo = Color(0xFFF7F8FC)
internal val Rosa = Color(0xFFFFEDF0)
internal val AzulClaro = Color(0xFFECF2FD)
internal val Azul = Color(0xFF365AA0)
internal val VerdeClaro = Color(0xFFE5F5ED)
internal val Verde = Color(0xFF23654F)
internal val VioletaClaro = Color(0xFFF0EBFC)
internal val Violeta = Color(0xFF55438F)
internal val Linea = Color(0xFFDCE2EE)

private val colores = lightColorScheme(
    primary = Coral, onPrimary = Color.White, primaryContainer = Rosa, onPrimaryContainer = Tinta,
    secondary = Azul, onSecondary = Color.White, secondaryContainer = AzulClaro, onSecondaryContainer = Tinta,
    tertiary = Verde, onTertiary = Color.White, tertiaryContainer = VerdeClaro, onTertiaryContainer = Verde,
    background = Fondo, onBackground = Tinta, surface = Color.White, onSurface = Tinta,
    surfaceVariant = AzulClaro, onSurfaceVariant = Pizarra, outline = Color(0xFF737E95), outlineVariant = Linea,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F3F9), surfaceContainerHigh = Color(0xFFE8EDF7),
    error = Color(0xFFAC2239), errorContainer = Rosa, onErrorContainer = Color(0xFF77152A),
)

private val fuentes = Typography(
    headlineLarge = TextStyle(fontSize = 35.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun HeridasAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colores,
        typography = fuentes,
        shapes = Shapes(
            small = RoundedCornerShape(9.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(26.dp),
        ),
        content = content,
    )
}
