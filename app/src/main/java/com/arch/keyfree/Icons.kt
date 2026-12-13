package com.arch.keyfree

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Keyfree line-icon set: every glyph is drawn with Canvas strokes inside a fixed
 * 24dp box, so icons sit on the same optical centre in every button (no font-baseline
 * drift). Original simple geometric drawings - no copied assets.
 */
@Composable
fun KfIcon(kind: String, tint: Color = Color.White, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        val sw = 1.8f * s
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color = tint, w: Float = sw) =
            drawLine(c, p(x1, y1), p(x2, y2), w, StrokeCap.Round)
        fun circle(cx: Float, cy: Float, r: Float, filled: Boolean = false, c: Color = tint) {
            if (filled) drawCircle(c, r * s, p(cx, cy))
            else drawCircle(c, r * s, p(cx, cy), style = Stroke(sw, cap = StrokeCap.Round))
        }
        fun rect(x: Float, y: Float, w: Float, h: Float, rad: Float = 0f, filled: Boolean = false, c: Color = tint) {
            val sz = Size(w * s, h * s); val tl = p(x, y)
            if (filled) drawRoundRect(c, tl, sz, androidx.compose.ui.geometry.CornerRadius(rad * s, rad * s))
            else drawRoundRect(c, tl, sz, androidx.compose.ui.geometry.CornerRadius(rad * s, rad * s), style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        fun poly(points: List<Pair<Float, Float>>, filled: Boolean = false, c: Color = tint, close: Boolean = true) {
            val path = Path()
            points.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.first * s, pt.second * s) else path.lineTo(pt.first * s, pt.second * s) }
            if (close) path.close()
            if (filled) drawPath(path, c) else drawPath(path, c, style = stroke)
        }
        fun diamond(cx: Float, cy: Float, r: Float, filled: Boolean = false, c: Color = tint) =
            poly(listOf(cx to cy - r, cx + r to cy, cx to cy + r, cx - r to cy), filled, c)

        when (kind) {
            "back" -> { line(15f, 4f, 7f, 12f); line(7f, 12f, 15f, 20f) }
            "chevL" -> { line(14.5f, 5f, 8f, 12f); line(8f, 12f, 14.5f, 19f) }
            "chevR" -> { line(9.5f, 5f, 16f, 12f); line(16f, 12f, 9.5f, 19f) }
            "chevU" -> { line(5f, 14.5f, 12f, 8f); line(12f, 8f, 19f, 14.5f) }
            "chevD" -> { line(5f, 9.5f, 12f, 16f); line(12f, 16f, 19f, 9.5f) }
            "copy" -> { rect(8.5f, 8.5f, 11f, 12f, 2f); poly(listOf(15.5f to 8.5f, 15.5f to 4f, 4.5f to 4f, 4.5f to 16f, 8.5f to 16f), filled = false, close = false) }
            "plus" -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            "minus" -> line(5f, 12f, 19f, 12f)
            "x" -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            "check" -> { line(4f, 12.5f, 9.5f, 18f); line(9.5f, 18f, 20f, 6.5f) }
            "dots" -> { circle(12f, 5f, 1.5f, true); circle(12f, 12f, 1.5f, true); circle(12f, 19f, 1.5f, true) }
            "diamond" -> diamond(12f, 12f, 6f, true)
            "diamondO" -> diamond(12f, 12f, 6.5f)
            "gear" -> {
                circle(12f, 12f, 3.2f)
                for (a in 0 until 8) {
                    withTransform({ rotate(a * 45f, p(12f, 12f)) }) {
                        rect(10.6f, 1.8f, 2.8f, 4.6f, 1f, filled = true)
                    }
                }
            }
            "cube" -> {
                poly(listOf(12f to 2.8f, 20f to 7.2f, 20f to 16.8f, 12f to 21.2f, 4f to 16.8f, 4f to 7.2f))
                line(4f, 7.2f, 12f, 11.8f); line(20f, 7.2f, 12f, 11.8f); line(12f, 11.8f, 12f, 21.2f)
            }
            "orbit3d" -> {
                // tilted ellipse + "3D" block ticks
                drawArc(tint, -30f, 300f, false, p(3f, 4.5f), Size(18f * s, 15f * s), style = stroke)
                poly(listOf(15f to 3.5f, 19.5f to 2.2f, 20.8f to 5.5f), filled = false)
                line(4.5f, 19.5f, 8.5f, 22.2f); line(8.5f, 22.2f, 6f, 18.5f)
                circle(8.5f, 12f, 1.6f, true)
            }
            "parent" -> {
                rect(3f, 3f, 10f, 10f, 2.5f); rect(11f, 11f, 10f, 10f, 2.5f)
                line(10f, 16f, 14f, 8f)
            }
            "grid" -> {
                line(8f, 3f, 8f, 21f); line(16f, 3f, 16f, 21f)
                line(3f, 9f, 21f, 9f); line(3f, 15f, 21f, 15f)
            }
            "bookmark" -> poly(listOf(6f to 3f, 18f to 3f, 18f to 21f, 12f to 15.5f, 6f to 21f))
            "prev" -> {
                line(13f, 5f, 6.5f, 12f); line(6.5f, 12f, 13f, 19f)
                line(16f, 8f, 21f, 8f); line(16f, 12f, 21f, 12f); line(16f, 16f, 21f, 16f)
            }
            "next" -> {
                line(11f, 5f, 17.5f, 12f); line(17.5f, 12f, 11f, 19f)
                line(3f, 8f, 8f, 8f); line(3f, 12f, 8f, 12f); line(3f, 16f, 8f, 16f)
            }
            "play" -> poly(listOf(9f to 5.5f, 19f to 12f, 9f to 18.5f), filled = true)
            "pause" -> { rect(7f, 5f, 3.2f, 14f, 0.8f, filled = true); rect(13.8f, 5f, 3.2f, 14f, 0.8f, filled = true) }
            "layers" -> {
                poly(listOf(12f to 3.5f, 21f to 8.5f, 12f to 13.5f, 3f to 8.5f))
                poly(listOf(3f to 13f, 12f to 18f, 21f to 13f), filled = false, close = false)
                poly(listOf(3f to 17.5f, 12f to 22.5f, 21f to 17.5f), filled = false, close = false)
            }
            "undo" -> {
                drawArc(tint, 200f, 210f, false, p(4f, 4f), Size(16f * s, 16f * s), style = stroke)
                poly(listOf(4f to 10f, 9f to 5f, 13f to 10.5f), filled = false, close = false)
            }
            "redo" -> {
                drawArc(tint, 130f, 210f, false, p(4f, 4f), Size(16f * s, 16f * s), style = stroke)
                poly(listOf(20f to 10f, 15f to 5f, 11f to 10.5f), filled = false, close = false)
            }
            "eye" -> {
                val path = Path()
                path.moveTo(2.5f * s, 12f * s)
                path.quadraticBezierTo(12f * s, 4f * s, 21.5f * s, 12f * s)
                path.quadraticBezierTo(12f * s, 20f * s, 2.5f * s, 12f * s)
                drawPath(path, tint, style = stroke)
                circle(12f, 12f, 2.6f, true)
            }
            "eyeOff" -> {
                val path = Path()
                path.moveTo(2.5f * s, 12f * s)
                path.quadraticBezierTo(12f * s, 4f * s, 21.5f * s, 12f * s)
                path.quadraticBezierTo(12f * s, 20f * s, 2.5f * s, 12f * s)
                drawPath(path, tint.copy(alpha = 0.55f), style = stroke)
                line(4f, 4f, 20f, 20f)
            }
            "media" -> {
                rect(3f, 4.5f, 18f, 15f, 2.5f)
                circle(8.4f, 9.4f, 1.7f)
                poly(listOf(4f to 18f, 9.5f to 12f, 13f to 15.5f, 16f to 12.8f, 20f to 18f), filled = false, close = false)
            }
            "music" -> {
                line(9f, 19f, 9f, 5f); line(9f, 5f, 19f, 3.5f); line(19f, 3.5f, 19f, 17f)
                circle(6f, 19f, 3f, true); circle(16f, 17f, 3f, true)
            }
            "text" -> {
                line(4f, 5f, 20f, 5f); line(12f, 5f, 12f, 20f); line(8.5f, 20f, 15.5f, 20f)
                circle(4.5f, 10f, 1.1f, true); circle(4.5f, 14.5f, 1.1f, true); circle(4.5f, 19f, 1.1f, true)
            }
            "solid" -> {
                rect(3.5f, 3.5f, 17f, 17f, 2f)
                withTransform({ clipPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(p(4f, 4f), Size(16f * s, 16f * s))) }) }) {
                    line(5f, 20f, 20f, 5f); line(3f, 14f, 14f, 3f); line(10f, 21f, 21f, 10f)
                }
            }
            "adjustment" -> {
                circle(12f, 12f, 8.5f)
                val half = Path()
                half.moveTo(12f * s, 3.5f * s)
                half.arcTo(androidx.compose.ui.geometry.Rect(p(3.5f, 3.5f), Size(17f * s, 17f * s)), -90f, 180f, false)
                half.close()
                drawPath(half, tint)
            }
            "null" -> {
                line(4f, 9f, 4f, 4f); line(4f, 4f, 9f, 4f)
                line(15f, 4f, 20f, 4f); line(20f, 4f, 20f, 9f)
                line(20f, 15f, 20f, 20f); line(20f, 20f, 15f, 20f)
                line(9f, 20f, 4f, 20f); line(4f, 20f, 4f, 15f)
                line(12f, 8.5f, 12f, 15.5f); line(8.5f, 12f, 15.5f, 12f)
            }
            "shape" -> diamond(12f, 12f, 8f)
            "vector" -> {
                poly(listOf(12f to 3f, 19f to 17f, 12f to 21f, 5f to 17f))
                circle(12f, 12.5f, 1.8f, true)
                line(12f, 3f, 12f, 10f)
            }
            "camera" -> {
                rect(3f, 8f, 18f, 12f, 2.5f)
                circle(12f, 14f, 3.6f)
                line(8f, 8f, 10f, 5f); line(10f, 5f, 15f, 5f); line(15f, 5f, 17f, 8f)
            }
            "edit" -> {
                val body = Path()
                body.moveTo(4f * s, 20f * s); body.lineTo(5.2f * s, 15.2f * s); body.lineTo(16.5f * s, 3.9f * s)
                body.lineTo(20.1f * s, 7.5f * s); body.lineTo(8.8f * s, 18.8f * s); body.close()
                drawPath(body, tint, style = stroke)
                line(14.2f, 6.2f, 17.8f, 9.8f)
            }
            "move" -> {
                circle(12f, 12f, 7f)
                circle(12f, 12f, 1.8f, true)
                line(12f, 2.5f, 12f, 5.5f); line(12f, 18.5f, 12f, 21.5f)
                line(2.5f, 12f, 5.5f, 12f); line(18.5f, 12f, 21.5f, 12f)
            }
            "mask" -> {
                rect(3f, 5f, 18f, 14f, 3f)
                drawOval(tint, p(8f, 8.5f), Size(8f * s, 7f * s), style = stroke)
            }
            "puppet" -> {
                circle(12f, 5.5f, 2.4f, true)
                line(12f, 8f, 5f, 20f); line(12f, 8f, 19f, 20f); line(5f, 20f, 19f, 20f)
                line(8.5f, 14.5f, 15.5f, 14.5f)
            }
            "params" -> {
                line(6f, 4f, 6f, 20f); line(12f, 4f, 12f, 20f); line(18f, 4f, 18f, 20f)
                circle(6f, 9f, 1.9f, true); circle(12f, 15f, 1.9f, true); circle(18f, 7f, 1.9f, true)
            }
            "trash" -> {
                line(4f, 6.5f, 20f, 6.5f)
                line(9.5f, 6.5f, 9.5f, 4f); line(9.5f, 4f, 14.5f, 4f); line(14.5f, 4f, 14.5f, 6.5f)
                poly(listOf(6f to 6.5f, 7.2f to 20f, 16.8f to 20f, 18f to 6.5f), filled = false, close = false)
                line(10f, 10f, 10f, 16.5f); line(14f, 10f, 14f, 16.5f)
            }
            "trimL" -> {
                line(3.5f, 4f, 3.5f, 20f)
                poly(listOf(17f to 7f, 8f to 12f, 17f to 17f), filled = false, close = false)
                rect(14.5f, 9.5f, 4.5f, 5f, 1f, filled = true)
            }
            "trimR" -> {
                line(20.5f, 4f, 20.5f, 20f)
                poly(listOf(7f to 7f, 16f to 12f, 7f to 17f), filled = false, close = false)
                rect(5f, 9.5f, 4.5f, 5f, 1f, filled = true)
            }
            "split" -> {
                circle(6.5f, 6.5f, 2.6f); circle(6.5f, 17.5f, 2.6f)
                line(8.5f, 8.5f, 20f, 18f); line(8.5f, 15.5f, 20f, 6f)
            }
            "sparkle" -> poly(listOf(12f to 2.5f, 14.2f to 9.8f, 21.5f to 12f, 14.2f to 14.2f, 12f to 21.5f, 9.8f to 14.2f, 2.5f to 12f, 9.8f to 9.8f), filled = true)
            "graph" -> {
                line(4f, 4f, 4f, 20f); line(4f, 20f, 20f, 20f)
                poly(listOf(4f to 17f, 9f to 11f, 13f to 13.5f, 20f to 5f), filled = false, close = false)
                circle(9f, 11f, 1.4f, true); circle(13f, 13.5f, 1.4f, true); circle(20f, 5f, 1.4f, true)
            }
            "transform" -> {
                line(12f, 3f, 12f, 8f); poly(listOf(9.5f to 6f, 12f to 2.8f, 14.5f to 6f), filled = false, close = false)
                line(12f, 16f, 12f, 21f); poly(listOf(9.5f to 18f, 12f to 21.2f, 14.5f to 18f), filled = false, close = false)
                line(3f, 12f, 8f, 12f); poly(listOf(6f to 9.5f, 2.8f to 12f, 6f to 14.5f), filled = false, close = false)
                line(16f, 12f, 21f, 12f); poly(listOf(18f to 9.5f, 21.2f to 12f, 18f to 14.5f), filled = false, close = false)
            }
            "list" -> {
                line(8f, 6f, 20f, 6f); line(8f, 12f, 20f, 12f); line(8f, 18f, 20f, 18f)
                circle(4.5f, 6f, 1.3f, true); circle(4.5f, 12f, 1.3f, true); circle(4.5f, 18f, 1.3f, true)
            }
            "psd" -> {
                rect(4f, 3.5f, 16f, 17f, 2f)
                line(4f, 9f, 20f, 9f); line(9f, 9f, 9f, 20.5f); line(14.5f, 9f, 14.5f, 20.5f)
            }
            else -> circle(12f, 12f, 6f)
        }
    }
}
