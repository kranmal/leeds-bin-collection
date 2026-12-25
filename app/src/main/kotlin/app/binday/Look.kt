package app.binday

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class BinColours(val field: Color, val deep: Color, val front: Color, val shade: Color, val light: Color)

val Bin.colours get() = when (this) {
    Bin.Green -> GREEN
    Bin.Black -> BLACK
    Bin.Brown -> BROWN
}
private val GREEN = BinColours(Color(0xFF1B7A43), Color(0xFF0E4F2A), Color(0xFF23935A), Color(0xFF13623A), Color(0xFF6CC894))
private val BLACK = BinColours(Color(0xFF444C53), Color(0xFF1B1F23), Color(0xFF30363B), Color(0xFF16191C), Color(0xFF78828A))
private val BROWN = BinColours(Color(0xFF8A5530), Color(0xFF55301A), Color(0xFF79482A), Color(0xFF4B2A16), Color(0xFFC08A61))

val Condensed = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold))

@Composable
fun BinTheme(content: @Composable () -> Unit) {
    val ink = Color(0xFF15191C); val pale = Color(0xFFEEF1F2)
    val colours = if (isSystemInDarkTheme()) darkColorScheme(
        primary = pale, onPrimary = ink, background = Color(0xFF181E22), onBackground = pale, surface = Color(0xFF181E22), onSurface = pale,
        surfaceVariant = Color(0xFF262E33), onSurfaceVariant = Color(0xFFA9B3B9), outline = Color(0xFF7D8890), outlineVariant = Color(0xFF30383D),
        surfaceContainer = Color(0xFF20272B), secondaryContainer = Color(0xFF39444B), onSecondaryContainer = pale, error = Color(0xFFFFB4AB),
    ) else lightColorScheme(
        primary = ink, onPrimary = Color.White, background = Color.White, onBackground = ink, surface = Color.White, onSurface = ink,
        surfaceVariant = Color(0xFFF1F3F3), onSurfaceVariant = Color(0xFF586169), outline = Color(0xFF7A848B), outlineVariant = Color(0xFFDDE1E3),
        surfaceContainer = Color(0xFFF4F6F6), secondaryContainer = Color(0xFFDFE4E6), onSecondaryContainer = ink,
    )
    val t = Typography()
    MaterialTheme(colours, typography = t.copy(
        displayMedium = t.displayMedium.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold),
    ), content = content)
}

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
private val SHADOW = path("M30 164H112L100 171H36Z")
private val WHEELS = path("M24 158A9 11 0 1 1 42 158A9 11 0 1 1 24 158ZM78 158A9 11 0 1 1 96 158A9 11 0 1 1 78 158Z")
private val HANDLE = path("M38 5H82Q88 5 88 11V19H32V11Q32 5 38 5Z")
private val FRONT = path("M18 38H102L92 157Q91 163 85 163H35Q29 163 28 157Z")
private val SIDE = path("M76 38H102L92 157Q91 163 85 163H70Z")
private val UNDER = path("M18 38H102L101 47H19Z")
private val LID = path("M9 27Q11 13 25 12H95Q109 13 111 27V35Q111 40 106 40H14Q9 40 9 35Z")
private val LID_SIDE = path("M80 12H95Q109 13 111 27V35Q111 40 106 40H84Z")
private val GLINT = path("M15 25Q18 17 27 17H78")
private val EDGE = path("M25 54L33 150")

/** Decorative: the bin is always named in text beside it. */
@Composable
fun BinPicture(bin: Bin, width: Dp, modifier: Modifier = Modifier) {
    val c = bin.colours
    Canvas(modifier.width(width).aspectRatio(120f / 172f)) {
        scale(size.width / 120f, Offset.Zero) {
            drawPath(SHADOW, Color.Black.copy(.3f)); drawPath(WHEELS, Color(0xFF0C0E0F))
            drawPath(HANDLE, c.shade); drawPath(FRONT, c.front); drawPath(SIDE, c.shade)
            drawPath(UNDER, Color.Black.copy(.27f)); drawPath(LID, c.front); drawPath(LID_SIDE, c.shade)
            drawPath(GLINT, c.light, style = Stroke(3f, cap = StrokeCap.Round))
            drawPath(EDGE, c.light, alpha = .7f, style = Stroke(2.5f, cap = StrokeCap.Round))
        }
    }
}

/** A row of Leeds terraces in shades of the bin's colour, windows lit after dark. */
@Composable
fun Terrace(deep: Color, lit: Boolean, modifier: Modifier = Modifier) {
    val glass = if (lit) Color(0xCCFFE6A3) else Color.White.copy(.25f)
    Canvas(modifier) {
        val s = size.height / 212f
        fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x * s, y * s), Size(w * s, h * s))
        var x = 0f
        while (x * s < size.width) {
            translate(x * s) {
                r(70f, 6f, 18f, 22f, Color.Black.copy(.2f)); r(67f, 2f, 24f, 6f, Color.Black.copy(.3f))
                r(0f, 28f, 100f, 36f, Color.Black.copy(.3f)); r(0f, 64f, 100f, 116f, Color.Black.copy(.19f))
                r(14f, 80f, 12f, 28f, glass); r(28f, 80f, 12f, 28f, glass); r(58f, 80f, 12f, 28f, glass); r(72f, 80f, 12f, 28f, glass)
                r(14f, 126f, 15f, 32f, glass); r(31f, 126f, 15f, 32f, glass); r(62f, 126f, 22f, 54f, Color.Black.copy(.27f))
            }
            x += 100f
        }
        r(0f, 180f, size.width / s, 32f, deep); r(0f, 180f, size.width / s, 4f, Color.White.copy(.2f))
    }
}

private fun icon(d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
    .addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .build()

object Icons {
    val Next = icon("M4 7h16M6 7l1 13h10l1 -13M9 4h6")
    val Calendar = icon("M4 6h16v14H4zM4 11h16M8 3v5M16 3v5")
    val Sort = icon("M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0 -14zM16 16l5 5")
    val Missed = icon("M12 4l9 16H3zM12 10v4M12 17v.1")
    val Bell = icon("M6 17V11a6 6 0 0 1 12 0v6l2 1H4zM10 21h4")
    val Tick = icon("M5 13l4 4L19 7")
    val Left = icon("M15 5l-7 7 7 7")
    val Right = icon("M9 5l7 7 -7 7")
}
