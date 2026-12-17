package com.anixart.desktop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import com.anixart.desktop.ui.SafeUriHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import anixart_desktop.composeapp.generated.resources.Res
import anixart_desktop.composeapp.generated.resources.product_sans_medium
import anixart_desktop.composeapp.generated.resources.roboto_medium
import anixart_desktop.composeapp.generated.resources.roboto_regular
import anixart_desktop.composeapp.generated.resources.ytsans_medium
import org.jetbrains.compose.resources.Font

val AnixDarkBackground = Color(0xFF121212)
val AnixSurface = Color(0xFF1A1A1A)
val AnixSurfaceElevated = Color(0xFF252525)
val AnixSurfaceVariant = Color(0xFF2C2C2C)
val AnixPrimary = Color(0xFFFF4081)
val AnixLavender = Color(0xFFE8DEF8)
val AnixActiveIndicator = Color(0xFF494458)
val AnixActiveChip = Color(0xFF3A3748)
val AnixRailActionBg = Color(0xFF343434)
val AnixNavIconUnselected = Color(0xFF9E9E9E)
val AnixTextPrimary = Color(0xFFF0F0F3)
val AnixTextSecondary = Color(0xFF9E9E9E)
val AnixOnPrimary = Color.White

val AnixArticleText = Color(0xFFE0E0E0)
val AnixTextTertiary = Color(0xFF757575)
val AnixVotePositive = Color(0xFF70A873)
val AnixVoteNegative = Color(0xFFC24F4E)
val AnixHashtag = Color(0xE66974AD)
val AnixLink = Color(0xFF428BF0)
val AnixSeparator = Color(0x1AFFFFFF)

val AnixStatusWatchingBg = Color(0x3D70A873)
val AnixStatusWatchingIcon = Color(0xFFA9D8AB)
val AnixStatusWatchingBadge = Color(0xFF2D6E35)

val AnixStatusPlanBg = Color(0x3DA770AC)
val AnixStatusPlanIcon = Color(0xFFDDB3E0)
val AnixStatusPlanBadge = Color(0xFF7E3E88)

val AnixStatusCompletedBg = Color(0x3D6974AD)
val AnixStatusCompletedIcon = Color(0xFFB8C0EC)
val AnixStatusCompletedBadge = Color(0xFF3E4D9E)

val AnixStatusHoldOnBg = Color(0x3DDB9D39)
val AnixStatusHoldOnIcon = Color(0xFFF2C46D)
val AnixStatusHoldOnBadge = Color(0xFFE0A93A)

val AnixStatusDroppedBg = Color(0x3DC24F4E)
val AnixStatusDroppedIcon = Color(0xFFF2A7A5)
val AnixStatusDroppedBadge = Color(0xFFA83434)

val AnixFavoriteActiveBg = Color(0x3DF04E5C)
val AnixFavoriteActiveIcon = Color(0xFFF7A3AA)
val AnixTileDefaultBg = Color(0xFF252525)
val AnixTileDefaultIcon = Color(0xFFBDBDBD)

val AnixLogoGradStart = Color(0xFFFDAA77)
val AnixLogoGradMid = Color(0xFFFF5A67)
val AnixLogoGradEnd = Color(0xFFFA2961)

private val DarkColorScheme = darkColorScheme(
    primary = AnixLavender,
    onPrimary = Color(0xFF1E1B24),
    primaryContainer = AnixActiveIndicator,
    onPrimaryContainer = AnixLavender,
    secondary = AnixPrimary,
    onSecondary = Color.White,
    background = AnixDarkBackground,
    surface = AnixSurface,
    surfaceVariant = AnixSurfaceVariant,
    onBackground = AnixTextPrimary,
    onSurface = AnixTextPrimary,
    onSurfaceVariant = AnixTextSecondary
)

@Composable
fun anixartDisplayFontFamily(): FontFamily = FontFamily(
    Font(Res.font.ytsans_medium, FontWeight.Medium),
    Font(Res.font.ytsans_medium, FontWeight.Bold)
)

@Composable
fun anixartUiFontFamily(): FontFamily = FontFamily(
    Font(Res.font.roboto_medium, FontWeight.Normal),
    Font(Res.font.roboto_medium, FontWeight.Medium),
    Font(Res.font.product_sans_medium, FontWeight.SemiBold),
    Font(Res.font.product_sans_medium, FontWeight.Bold)
)

@Composable
fun articleFontFamily(): FontFamily = FontFamily(
    Font(Res.font.roboto_regular, FontWeight.Normal),
    Font(Res.font.roboto_medium, FontWeight.Medium)
)

@Composable
fun AnixartTheme(content: @Composable () -> Unit) {
    val uiFont = anixartUiFontFamily()
    val displayFont = anixartDisplayFontFamily()

    val typography = Typography(
        headlineLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 28.sp),
        headlineMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 24.sp),
        titleLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 16.sp),
        bodyLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Normal, fontSize = 15.sp),
        bodyMedium = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Normal, fontSize = 13.sp),
        labelLarge = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 13.sp),
        labelSmall = TextStyle(fontFamily = uiFont, fontWeight = FontWeight.Medium, fontSize = 11.sp)
    )

    val systemUri = LocalUriHandler.current
    val safeUri = remember(systemUri) { if (systemUri is SafeUriHandler) systemUri else SafeUriHandler(systemUri) }
    CompositionLocalProvider(LocalUriHandler provides safeUri) {
        MaterialTheme(
            colorScheme = DarkColorScheme,
            typography = typography,
            content = content
        )
    }
}
