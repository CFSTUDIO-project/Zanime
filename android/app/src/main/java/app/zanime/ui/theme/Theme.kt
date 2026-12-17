package app.zanime.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zanime.R

/** Dark ink pages with one violet accent, taken from the diagonal of the Z mark. */
object ZColors {
    val Ink = Color(0xFF0E0C13)
    val Panel = Color(0xFF17141F)
    val Panel2 = Color(0xFF211D2C)
    val Line = Color(0xFF2C2738)
    val Text = Color(0xFFF3F0F8)
    val Muted = Color(0xFFA59FB5)
    val Faint = Color(0xFF6F6981)
    val Violet = Color(0xFF8E6BFF)
    val VioletDeep = Color(0xFF4B2FB8)
    val Periwinkle = Color(0xFF7FA8FF)
    val Error = Color(0xFFFF6B6B)
    val Success = Color(0xFF3DD68C)
    val BrandInk = Color(0xFFF4F2F9)
    val Tittle = Color(0xFFA78BFF)
}

@OptIn(ExperimentalTextApi::class)
private fun dmSans(weight: Int) = Font(
    resId = R.font.dm_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** DM Sans for the interface, Anton for titles, like the lettering on a volume cover. */
val DmSans = FontFamily(dmSans(400), dmSans(500), dmSans(600), dmSans(700))
val Anton = FontFamily(Font(R.font.anton))

private fun display(size: Int, line: Int) =
    TextStyle(fontFamily = Anton, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.3.sp)

private fun ui(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = DmSans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val type = Typography(
    displayLarge = display(44, 50),
    displayMedium = display(32, 38),
    displaySmall = display(28, 34),
    headlineLarge = display(28, 34),
    headlineMedium = display(24, 30),
    headlineSmall = display(21, 27),
    titleLarge = ui(19, 25, FontWeight.Bold),
    titleMedium = ui(16, 22, FontWeight.Bold),
    titleSmall = ui(13, 18, FontWeight.SemiBold),
    bodyLarge = ui(16, 24),
    bodyMedium = ui(14, 21),
    bodySmall = ui(12, 17),
    labelLarge = ui(15, 20, FontWeight.Bold),
    labelMedium = ui(13, 17, FontWeight.Medium),
    labelSmall = ui(11, 14, FontWeight.Medium),
)

private val scheme = darkColorScheme(
    primary = ZColors.Violet,
    onPrimary = ZColors.Ink,
    primaryContainer = ZColors.VioletDeep,
    onPrimaryContainer = ZColors.Text,
    secondary = ZColors.Periwinkle,
    onSecondary = ZColors.Ink,
    secondaryContainer = ZColors.Panel2,
    onSecondaryContainer = ZColors.Text,
    background = ZColors.Ink,
    onBackground = ZColors.Text,
    surface = ZColors.Ink,
    onSurface = ZColors.Text,
    surfaceVariant = ZColors.Panel2,
    onSurfaceVariant = ZColors.Muted,
    surfaceContainerLowest = ZColors.Ink,
    surfaceContainerLow = ZColors.Panel,
    surfaceContainer = ZColors.Panel,
    surfaceContainerHigh = ZColors.Panel2,
    surfaceContainerHighest = ZColors.Panel2,
    outline = ZColors.Line,
    outlineVariant = ZColors.Line,
    error = ZColors.Error,
    onError = ZColors.Ink,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

/** The Z diagonal as corners, used for buttons and chips. */
val Slant = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp)
val SmallSlant = CutCornerShape(topEnd = 7.dp, bottomStart = 7.dp)

/** A panel whose bottom edge rises to the right, like a slanted manga gutter. */
object SlantBottom : Shape {
    val rise = 22.dp

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val lift = with(density) { rise.toPx() }
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - lift)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun ZanimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}
