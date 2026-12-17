package app.zanime.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import app.zanime.ui.brand.BrandPaths
import app.zanime.ui.theme.ZColors

/** The mark and wordmark as paths, in the 108-unit space the brand generator uses. */
class BrandShapes {
    val top = parse(BrandPaths.TOP)
    val diagonal = parse(BrandPaths.DIAGONAL)
    val bottom = parse(BrandPaths.BOTTOM)
    val tittle = parse(BrandPaths.TITTLE)
    val letters = BrandPaths.LETTERS.map(::parse)

    private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()

    companion object {
        /** Centre of the mark in brand units. */
        val CENTER = Offset(54f, 54f)
        val Ink: Brush = SolidColor(ZColors.BrandInk)
        val Violet: Brush = Brush.linearGradient(
            colors = listOf(Color(0xFFA78BFF), Color(0xFF6D47E8)),
            start = Offset(70f, 33f),
            end = Offset(38f, 75f),
        )
    }
}

/** Draws one brand path with the mark's centre placed at [at], scaled by [unit] and turned. */
fun DrawScope.brandPath(
    path: Path,
    brush: Brush,
    at: Offset,
    unit: Float,
    angle: Float = 0f,
    alpha: Float = 1f,
) {
    withTransform({
        translate(at.x - BrandShapes.CENTER.x * unit, at.y - BrandShapes.CENTER.y * unit)
        scale(unit, unit, pivot = Offset.Zero)
        rotate(angle, pivot = BrandShapes.CENTER)
    }) {
        drawPath(path, brush, alpha = alpha)
    }
}

/** The mark pulled apart, for moments when something is broken. */
@Composable
fun BrokenMark(modifier: Modifier = Modifier.size(168.dp)) {
    val shapes = remember { BrandShapes() }
    Canvas(modifier) {
        val unit = size.minDimension / 64f
        val center = Offset(size.width / 2, size.height / 2)
        val muted: Brush = SolidColor(ZColors.Line)
        brandPath(shapes.top, BrandShapes.Ink, center + Offset(-6f, -6f) * unit, unit, angle = -9f)
        brandPath(shapes.diagonal, BrandShapes.Violet, center + Offset(3f, 0f) * unit, unit, angle = 7f)
        brandPath(shapes.bottom, muted, center + Offset(8f, 9f) * unit, unit, angle = 14f)
    }
}
