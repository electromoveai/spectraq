package com.spectraq.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Raw RGB hex codes for tokens (0xRRGGBB) to allow WCAG contrast verification
 * without Android framework dependencies in JUnit tests.
 */
object FreshColorHex {
    // Light
    const val BG_LIGHT = 0xF4F6F9L
    const val CARD_LIGHT = 0xFFFFFFL
    const val INK_LIGHT = 0x0B1220L
    const val INK2_LIGHT = 0x334155L
    const val LINE_LIGHT = 0xCBD5E1L
    const val BRAND_LIGHT = 0x1D4ED8L
    const val BRAND_INK_LIGHT = 0xFFFFFFL
    const val OK_LIGHT = 0x047857L
    const val OK_BG_LIGHT = 0xD1FAE5L
    const val WARN_LIGHT = 0x92400EL
    const val WARN_BG_LIGHT = 0xFEF3C7L
    const val BAD_LIGHT = 0xB91C1CL
    const val BAD_BG_LIGHT = 0xFEE2E2L
    const val MUTED_LIGHT = 0xE2E8F0L
    const val TRACK_LIGHT = 0xE2E8F0L
    const val GREEN_LIGHT = 0x059669L
    const val AMBER_LIGHT = 0xD97706L
    const val RED_LIGHT = 0xDC2626L

    // Dark
    const val BG_DARK = 0x0B1020L
    const val CARD_DARK = 0x151C2FL
    const val INK_DARK = 0xF8FAFCL
    const val INK2_DARK = 0xCBD5E1L
    const val LINE_DARK = 0x334155L
    const val BRAND_DARK = 0x60A5FAL
    const val BRAND_INK_DARK = 0x0B1020L
    const val OK_DARK = 0x6EE7B7L
    const val OK_BG_DARK = 0x064E3BL
    const val WARN_DARK = 0xFCD34DL
    const val WARN_BG_DARK = 0x451A03L
    const val BAD_DARK = 0xFCA5A5L
    const val BAD_BG_DARK = 0x450A0AL
    const val MUTED_DARK = 0x1E293BL
    const val TRACK_DARK = 0x26324AL
    const val GREEN_DARK = 0x34D399L
    const val AMBER_DARK = 0xF59E0BL
    const val RED_DARK = 0xF87171L
}

data class FreshColorScheme(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val ink2: Color,
    val line: Color,
    val brand: Color,
    val brandInk: Color,
    val ok: Color,
    val okBg: Color,
    val warn: Color,
    val warnBg: Color,
    val bad: Color,
    val badBg: Color,
    val muted: Color,
    val track: Color,
    val green: Color,
    val amber: Color,
    val red: Color
)

val LightFreshColorScheme = FreshColorScheme(
    bg = Color(FreshColorHex.BG_LIGHT or 0xFF000000L),
    card = Color(FreshColorHex.CARD_LIGHT or 0xFF000000L),
    ink = Color(FreshColorHex.INK_LIGHT or 0xFF000000L),
    ink2 = Color(FreshColorHex.INK2_LIGHT or 0xFF000000L),
    line = Color(FreshColorHex.LINE_LIGHT or 0xFF000000L),
    brand = Color(FreshColorHex.BRAND_LIGHT or 0xFF000000L),
    brandInk = Color(FreshColorHex.BRAND_INK_LIGHT or 0xFF000000L),
    ok = Color(FreshColorHex.OK_LIGHT or 0xFF000000L),
    okBg = Color(FreshColorHex.OK_BG_LIGHT or 0xFF000000L),
    warn = Color(FreshColorHex.WARN_LIGHT or 0xFF000000L),
    warnBg = Color(FreshColorHex.WARN_BG_LIGHT or 0xFF000000L),
    bad = Color(FreshColorHex.BAD_LIGHT or 0xFF000000L),
    badBg = Color(FreshColorHex.BAD_BG_LIGHT or 0xFF000000L),
    muted = Color(FreshColorHex.MUTED_LIGHT or 0xFF000000L),
    track = Color(FreshColorHex.TRACK_LIGHT or 0xFF000000L),
    green = Color(FreshColorHex.GREEN_LIGHT or 0xFF000000L),
    amber = Color(FreshColorHex.AMBER_LIGHT or 0xFF000000L),
    red = Color(FreshColorHex.RED_LIGHT or 0xFF000000L)
)

val DarkFreshColorScheme = FreshColorScheme(
    bg = Color(FreshColorHex.BG_DARK or 0xFF000000L),
    card = Color(FreshColorHex.CARD_DARK or 0xFF000000L),
    ink = Color(FreshColorHex.INK_DARK or 0xFF000000L),
    ink2 = Color(FreshColorHex.INK2_DARK or 0xFF000000L),
    line = Color(FreshColorHex.LINE_DARK or 0xFF000000L),
    brand = Color(FreshColorHex.BRAND_DARK or 0xFF000000L),
    brandInk = Color(FreshColorHex.BRAND_INK_DARK or 0xFF000000L),
    ok = Color(FreshColorHex.OK_DARK or 0xFF000000L),
    okBg = Color(FreshColorHex.OK_BG_DARK or 0xFF000000L),
    warn = Color(FreshColorHex.WARN_DARK or 0xFF000000L),
    warnBg = Color(FreshColorHex.WARN_BG_DARK or 0xFF000000L),
    bad = Color(FreshColorHex.BAD_DARK or 0xFF000000L),
    badBg = Color(FreshColorHex.BAD_BG_DARK or 0xFF000000L),
    muted = Color(FreshColorHex.MUTED_DARK or 0xFF000000L),
    track = Color(FreshColorHex.TRACK_DARK or 0xFF000000L),
    green = Color(FreshColorHex.GREEN_DARK or 0xFF000000L),
    amber = Color(FreshColorHex.AMBER_DARK or 0xFF000000L),
    red = Color(FreshColorHex.RED_DARK or 0xFF000000L)
)

object FreshDimens {
    val touchMin: Dp = 48.dp
    val btnHuge: Dp = 76.dp
    val tabHeight: Dp = 64.dp
    val spaceGutter: Dp = 16.dp
    val spaceCard: Dp = 16.dp
    val spaceGap: Dp = 12.dp
    val radiusCard: Dp = 16.dp
    val radiusBtn: Dp = 12.dp
    val radiusBtnHuge: Dp = 18.dp
    val maxContentWidth: Dp = 480.dp
    val checkBox: Dp = 48.dp
    val bottomContentPadding: Dp = 110.dp
}

object FreshTypography {
    val gaugeXl = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W800,
        fontSize = 60.sp,
        fontFeatureSettings = "tnum"
    )
    val gauge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W800,
        fontSize = 36.sp,
        fontFeatureSettings = "tnum"
    )
    val title = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W700,
        fontSize = 24.sp
    )
    val big = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W700,
        fontSize = 20.sp
    )
    val status = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W700,
        fontSize = 19.sp
    )
    val body = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W400,
        fontSize = 17.sp
    )
    val coach = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W400,
        fontSize = 19.sp
    )
    val label = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W700,
        fontSize = 14.sp,
        letterSpacing = 0.04.em
    )
    val small = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W400,
        fontSize = 14.sp
    )
    val hint = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.W400,
        fontSize = 16.sp
    )
}

val LocalFreshColors = staticCompositionLocalOf { LightFreshColorScheme }

object FreshTheme {
    val colors: FreshColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalFreshColors.current

    val dimens: FreshDimens
        get() = FreshDimens

    val typography: FreshTypography
        get() = FreshTypography
}

@Composable
fun FreshTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkFreshColorScheme else LightFreshColorScheme
    CompositionLocalProvider(
        LocalFreshColors provides colors,
        content = content
    )
}
