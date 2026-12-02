package com.sonchasapps.ilfa_analitics.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.material3.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import ilfa_analitics.app.shared.generated.resources.Res
import ilfa_analitics.app.shared.generated.resources.roboto_bold
import ilfa_analitics.app.shared.generated.resources.roboto_medium
import ilfa_analitics.app.shared.generated.resources.roboto_regular
import org.jetbrains.compose.resources.Font

object IlfaColors {
    val Canvas = Color(0xFFFFFFFF)
    val Surface = Color(0xFFFBFBFC)
    val SurfaceSoft = Color(0xFFF6F6F8)
    val TextPrimary = Color(0xFF111111)
    val TextSecondary = Color(0xFF8D8D93)
    val TextMuted = Color(0xFFA5A5AA)
    val Divider = Color(0xFFD8D8DB)
    val BorderSubtle = Color(0xFFEEEEF1)
    val AccentBlue = Color(0xFFBFD8E6)
    val AccentLavender = Color(0xFFD3D7EC)
    val AccentBlueStrong = Color(0xFF78A9F5)
    val AccentBluePale = Color(0xFFE6EEF9)
    val AccentLavenderPale = Color(0xFFEEEAFE)
    val ChartNeutral = Color(0xFFC8CBD4)
    val SuccessMuted = Color(0xFF9DBEAD)
    val WarningMuted = Color(0xFFD9C69B)
    val ErrorMuted = Color(0xFFD8A5A5)
}

object IlfaSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val pageSide = 40.dp
    val navGap = 52.dp
    val panelRadius = 20.dp
    val smallRadius = 14.dp
    val buttonRadius = 18.dp
}

object IlfaType {
    val pageTitle = 32.sp
    val sectionTitle = 24.sp
    val cardTitle = 19.sp
    val body = 17.sp
    val secondary = 15.sp
    val metadata = 12.sp
    val nav = 19.sp
}

@Composable
fun IlfaRoboto(): FontFamily {
    return FontFamily(
        Font(Res.font.roboto_regular, FontWeight.Normal),
        Font(Res.font.roboto_medium, FontWeight.Medium),
        Font(Res.font.roboto_bold, FontWeight.Bold),
    )
}

@Composable
fun IlfaTheme(content: @Composable () -> Unit) {
    val family = IlfaRoboto()
    val typography = Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 40.sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = IlfaType.pageTitle),
        headlineSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = IlfaType.sectionTitle),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = IlfaType.cardTitle),
        bodyLarge = TextStyle(fontFamily = family, fontSize = IlfaType.body),
        bodyMedium = TextStyle(fontFamily = family, fontSize = IlfaType.secondary),
        labelSmall = TextStyle(fontFamily = family, fontSize = IlfaType.metadata),
    )
    val scheme = lightColorScheme(
        background = IlfaColors.Canvas,
        surface = IlfaColors.Surface,
        onSurface = IlfaColors.TextPrimary,
        onBackground = IlfaColors.TextPrimary,
        primary = IlfaColors.AccentBlueStrong,
        secondary = IlfaColors.AccentLavender,
        outlineVariant = IlfaColors.BorderSubtle,
        outline = IlfaColors.Divider,
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}