@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaPaint
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.zaryob.fumiha.core.ui.DrawText
import io.github.zaryob.fumiha.ink.CommonSoftwareInk
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.cValuesOf
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.cValue
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.PathUtils
import org.jetbrains.skia.PathVerb
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFAttributedStringRef
import platform.CoreGraphics.*
import platform.CoreText.CTLineCreateWithAttributedString
import platform.CoreText.CTLineDraw
import platform.CoreText.CTLineGetTypographicBounds
import platform.CoreText.CTLineRef
import platform.CoreText.kCTFontAttributeName
import platform.CoreText.kCTForegroundColorFromContextAttributeName
import platform.CoreText.kCTKernAttributeName
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSAttributedString
import platform.Foundation.create
import platform.UIKit.UIFont
import platform.UIKit.UIFontDescriptorSystemDesignSerif
import platform.UIKit.UIFontWeightBold
import platform.UIKit.UIFontWeightMedium
import platform.UIKit.UIFontWeightRegular
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.round

/**
 * A page of a PDF as something the app's drawing can draw on: lines and shapes stay lines and
 * shapes, and a grain is kept as one small tile that the file repeats. It knows what a notebook page
 * is made of: plain and multiplied colours, strokes, dashes, clips, pictures and tiles. Text does not
 * come this way but by [PdfText].
 *
 * The app's own canvas draws to a bitmap only, and a page of those could neither be selected nor
 * printed sharp.
 */
internal class PdfCanvas(val context: CGContextRef) : Canvas {
    private val layers = ArrayDeque<Boolean>()
    private val patterns = HashMap<Pair<Shader, List<Double>>, CGPatternRef>()

    fun <T> use(block: (PdfCanvas) -> T): T = try {
        block(this)
    } finally {
        patterns.values.forEach { CGPatternRelease(it) }
        patterns.clear()
    }

    override fun save() {
        layers.addLast(false)
        CGContextSaveGState(context)
    }

    override fun restore() {
        if (layers.removeLast()) CGContextEndTransparencyLayer(context)
        CGContextRestoreGState(context)
    }

    override fun saveLayer(bounds: Rect, paint: Paint) {
        layers.addLast(true)
        CGContextSaveGState(context)
        CGContextSetAlpha(context, paint.alpha.toDouble())
        CGContextSetBlendMode(context, blend(paint.blendMode))
        CGContextBeginTransparencyLayer(context, null)
    }

    override fun translate(dx: Float, dy: Float) = CGContextTranslateCTM(context, dx.toDouble(), dy.toDouble())
    override fun scale(sx: Float, sy: Float) = CGContextScaleCTM(context, sx.toDouble(), sy.toDouble())
    override fun rotate(degrees: Float) = CGContextRotateCTM(context, degrees * kotlin.math.PI / 180.0)
    override fun skew(sx: Float, sy: Float) =
        CGContextConcatCTM(context, CGAffineTransformMake(1.0, sy.toDouble(), sx.toDouble(), 1.0, 0.0, 0.0))

    override fun concat(matrix: Matrix) = CGContextConcatCTM(context, CGAffineTransformMake(
        matrix[0, 0].toDouble(), matrix[0, 1].toDouble(), matrix[1, 0].toDouble(), matrix[1, 1].toDouble(),
        matrix[3, 0].toDouble(), matrix[3, 1].toDouble(),
    ))

    override fun clipRect(left: Float, top: Float, right: Float, bottom: Float, clipOp: ClipOp) {
        if (clipOp == ClipOp.Intersect) CGContextClipToRect(context, box(left, top, right, bottom))
        else {
            CGContextBeginPath(context)
            CGContextAddRect(context, CGContextGetClipBoundingBox(context))
            CGContextAddRect(context, box(left, top, right, bottom))
            CGContextEOClip(context)
        }
    }

    override fun clipPath(path: Path, clipOp: ClipOp) {
        val skia = path.asSkiaPath()
        CGContextBeginPath(context)
        if (clipOp == ClipOp.Difference) CGContextAddRect(context, CGContextGetClipBoundingBox(context))
        add(skia)
        if (clipOp == ClipOp.Difference || skia.fillMode == PathFillMode.EVEN_ODD) CGContextEOClip(context) else CGContextClip(context)
    }

    override fun drawLine(p1: Offset, p2: Offset, paint: Paint) = draw(paint, line = true) {
        CGContextMoveToPoint(context, p1.x.toDouble(), p1.y.toDouble())
        CGContextAddLineToPoint(context, p2.x.toDouble(), p2.y.toDouble())
    }

    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) =
        draw(paint) { CGContextAddRect(context, box(left, top, right, bottom)) }

    override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, radiusX: Float, radiusY: Float, paint: Paint) =
        draw(paint) {
            val path = CGPathCreateWithRoundedRect(box(left, top, right, bottom),
                min(radiusX, (right - left) / 2f).toDouble(), min(radiusY, (bottom - top) / 2f).toDouble(), null)
            CGContextAddPath(context, path)
            CGPathRelease(path)
        }

    override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) =
        draw(paint) { CGContextAddEllipseInRect(context, box(left, top, right, bottom)) }

    override fun drawCircle(center: Offset, radius: Float, paint: Paint) =
        drawOval(center.x - radius, center.y - radius, center.x + radius, center.y + radius, paint)

    override fun drawArc(
        left: Float, top: Float, right: Float, bottom: Float, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint,
    ) {
        val path = Path().apply {
            arcTo(Rect(left, top, right, bottom), startAngle, sweepAngle, forceMoveTo = true)
            if (useCenter) {
                lineTo((left + right) / 2f, (top + bottom) / 2f)
                close()
            }
        }
        drawPath(path, paint)
    }

    override fun drawPath(path: Path, paint: Paint) {
        val skia = path.asSkiaPath()
        draw(paint, evenOdd = skia.fillMode == PathFillMode.EVEN_ODD) { add(skia) }
    }

    override fun drawImage(image: ImageBitmap, topLeftOffset: Offset, paint: Paint) =
        picture(image, box(topLeftOffset.x, topLeftOffset.y, topLeftOffset.x + image.width, topLeftOffset.y + image.height), paint)

    override fun drawImageRect(
        image: ImageBitmap, srcOffset: IntOffset, srcSize: IntSize, dstOffset: IntOffset, dstSize: IntSize, paint: Paint,
    ) {
        // The part of the picture asked for fills the place asked for; the rest of it is clipped away.
        val sx = dstSize.width.toDouble() / srcSize.width
        val sy = dstSize.height.toDouble() / srcSize.height
        CGContextSaveGState(context)
        CGContextClipToRect(context, CGRectMake(dstOffset.x.toDouble(), dstOffset.y.toDouble(), dstSize.width.toDouble(), dstSize.height.toDouble()))
        picture(image, CGRectMake(dstOffset.x - srcOffset.x * sx, dstOffset.y - srcOffset.y * sy, image.width * sx, image.height * sy), paint)
        CGContextRestoreGState(context)
    }

    override fun drawPoints(pointMode: PointMode, points: List<Offset>, paint: Paint) {
        when (pointMode) {
            PointMode.Points -> points.forEach { drawLine(it, it, paint) }
            PointMode.Lines -> for (i in 0 until points.size - 1 step 2) drawLine(points[i], points[i + 1], paint)
            else -> points.zipWithNext { a, b -> drawLine(a, b, paint) }
        }
    }

    override fun drawRawPoints(pointMode: PointMode, points: FloatArray, paint: Paint) =
        drawPoints(pointMode, List(points.size / 2) { Offset(points[it * 2], points[it * 2 + 1]) }, paint)

    override fun drawVertices(vertices: Vertices, blendMode: BlendMode, paint: Paint) =
        throw UnsupportedOperationException("A PDF page draws no vertices")

    override fun enableZ() = Unit
    override fun disableZ() = Unit

    fun fillColor(color: Color) =
        CGContextSetRGBFillColor(context, color.red.toDouble(), color.green.toDouble(), color.blue.toDouble(), color.alpha.toDouble())

    private inline fun draw(paint: Paint, evenOdd: Boolean = false, line: Boolean = false, outline: () -> Unit) {
        CGContextSaveGState(context)
        CGContextSetBlendMode(context, blend(paint.blendMode))
        CGContextBeginPath(context)
        val stroked = line || paint.style == PaintingStyle.Stroke
        val dashed = stroked && paint.pathEffect != null
        if (stroked) {
            CGContextSetLineWidth(context, paint.strokeWidth.toDouble())
            CGContextSetLineCap(context, when (paint.strokeCap) {
                StrokeCap.Round -> CGLineCap.kCGLineCapRound
                StrokeCap.Square -> CGLineCap.kCGLineCapSquare
                else -> CGLineCap.kCGLineCapButt
            })
            CGContextSetLineJoin(context, when (paint.strokeJoin) {
                StrokeJoin.Round -> CGLineJoin.kCGLineJoinRound
                StrokeJoin.Bevel -> CGLineJoin.kCGLineJoinBevel
                else -> CGLineJoin.kCGLineJoinMiter
            })
            CGContextSetMiterLimit(context, paint.strokeMiterLimit.toDouble())
        }
        val color = paint.color
        val shader = paint.shader
        if (shader != null) setTile(paint, shader)
        else {
            fillColor(color)
            CGContextSetRGBStrokeColor(context, color.red.toDouble(), color.green.toDouble(), color.blue.toDouble(), color.alpha.toDouble())
        }
        outline()
        if (dashed) dash(paint)
        when {
            stroked && !dashed && shader == null -> CGContextStrokePath(context)
            stroked && !dashed -> {
                CGContextReplacePathWithStrokedPath(context)
                CGContextFillPath(context)
            }
            evenOdd -> CGContextEOFillPath(context)
            else -> CGContextFillPath(context)
        }
        CGContextRestoreGState(context)
    }

    /** Takes the path laid out so far apart into the dashes the paint asks for, each a shape to fill. */
    private fun dash(paint: Paint) {
        val path = CGContextCopyPath(context) ?: return
        val builder = org.jetbrains.skia.PathBuilder()
        val ref = StableRef.create(builder)
        CGPathApply(path, ref.asCPointer(), staticCFunction { info, element ->
            val into = info!!.asStableRef<org.jetbrains.skia.PathBuilder>().get()
            val part = element!!.pointed
            val points = part.points
            fun x(i: Int) = points!![i].x.toFloat()
            fun y(i: Int) = points!![i].y.toFloat()
            when (part.type) {
                CGPathElementType.kCGPathElementMoveToPoint -> into.moveTo(x(0), y(0))
                CGPathElementType.kCGPathElementAddLineToPoint -> into.lineTo(x(0), y(0))
                CGPathElementType.kCGPathElementAddQuadCurveToPoint -> into.quadTo(x(0), y(0), x(1), y(1))
                CGPathElementType.kCGPathElementAddCurveToPoint -> into.cubicTo(x(0), y(0), x(1), y(1), x(2), y(2))
                else -> into.closePath()
            }
        })
        ref.dispose()
        CGPathRelease(path)
        CGContextBeginPath(context)
        add(PathUtils.fillPathWithPaint(builder.detach(), paint.skiaPaint))
    }

    /**
     * Adds a path with its points on hundredths of a point of the page. The file writes every number
     * out in digits, and those past the hundredth only make it longer.
     */
    private fun add(path: org.jetbrains.skia.Path) {
        val place = CGContextGetCTM(context).useContents { doubleArrayOf(a, b, c, d, tx, ty) }
        val straight = place[1] == 0.0 && place[2] == 0.0 && place[0] != 0.0 && place[3] != 0.0
        fun x(value: Double) = if (straight) (round((value * place[0] + place[4]) * 100.0) / 100.0 - place[4]) / place[0] else value
        fun y(value: Double) = if (straight) (round((value * place[3] + place[5]) * 100.0) / 100.0 - place[5]) / place[3] else value
        fun x(point: org.jetbrains.skia.Point) = x(point.x.toDouble())
        fun y(point: org.jetbrains.skia.Point) = y(point.y.toDouble())
        for (segment in path) {
            if (segment == null) continue
            val p0 = segment.p0
            val p1 = segment.p1
            val p2 = segment.p2
            val p3 = segment.p3
            when (segment.verb) {
                PathVerb.MOVE -> CGContextMoveToPoint(context, x(p0!!), y(p0))
                PathVerb.LINE -> CGContextAddLineToPoint(context, x(p1!!), y(p1))
                PathVerb.QUAD -> CGContextAddQuadCurveToPoint(context, x(p1!!), y(p1), x(p2!!), y(p2))
                PathVerb.CUBIC -> CGContextAddCurveToPoint(context, x(p1!!), y(p1), x(p2!!), y(p2), x(p3!!), y(p3))
                // An arc of an ellipse; the usual cubic that stands for it.
                PathVerb.CONIC -> {
                    val pull = 4.0 * segment.conicWeight / (3.0 * (1.0 + segment.conicWeight))
                    fun toward(from: Float, to: Float) = from + (to - from) * pull
                    CGContextAddCurveToPoint(context, x(toward(p0!!.x, p1!!.x)), y(toward(p0.y, p1.y)),
                        x(toward(p2!!.x, p1.x)), y(toward(p2.y, p1.y)), x(p2), y(p2))
                }
                PathVerb.CLOSE -> CGContextClosePath(context)
                else -> Unit
            }
        }
    }

    /** Fills with the paint's tile, repeated from the page's corner as the screen repeats it. */
    private fun setTile(paint: Paint, shader: Shader) {
        val place = CGContextGetCTM(context)
        val matrix = place.useContents { listOf(a, b, c, d, tx, ty) }
        val pattern = patterns.getOrPut(shader to matrix) {
            val side = CommonSoftwareInk.GRAIN_PERIOD
            val tile = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(side, side)) }
            tile.erase(0)
            val whole = org.jetbrains.skia.Paint().apply {
                this.shader = paint.skiaPaint.shader
                colorFilter = paint.skiaPaint.colorFilter
            }
            org.jetbrains.skia.Canvas(tile).drawRect(org.jetbrains.skia.Rect.makeWH(side.toFloat(), side.toFloat()), whole)
            val image = cgImage(tile, opaque = false)
            val callbacks = cValue<CGPatternCallbacks> {
                version = 0u
                drawPattern = staticCFunction { info, into ->
                    val edge = CommonSoftwareInk.GRAIN_PERIOD.toDouble()
                    // Pictures are drawn from their foot up; the tile's cell counts down as the page does.
                    CGContextTranslateCTM(into, 0.0, edge)
                    CGContextScaleCTM(into, 1.0, -1.0)
                    CGContextSetInterpolationQuality(into, kCGInterpolationNone)
                    CGContextDrawImage(into, CGRectMake(0.0, 0.0, edge, edge), info?.reinterpret())
                }
                releaseInfo = staticCFunction { info -> CGImageRelease(info?.reinterpret()) }
            }
            memScoped {
                CGPatternCreate(image, CGRectMake(0.0, 0.0, side.toDouble(), side.toDouble()), place,
                    side.toDouble(), side.toDouble(), CGPatternTiling.kCGPatternTilingConstantSpacing, true, callbacks.getPointer(this))
            }!!
        }
        val space = CGColorSpaceCreatePattern(null)
        CGContextSetFillColorSpace(context, space)
        CGColorSpaceRelease(space)
        CGContextSetFillPattern(context, pattern, cValuesOf(paint.alpha.toDouble()))
    }

    private fun picture(image: ImageBitmap, place: CValue<CGRect>, paint: Paint) {
        val picture = cgImage(image.asSkiaBitmap(), opaque = !image.hasAlpha)
        CGContextSaveGState(context)
        CGContextSetAlpha(context, paint.alpha.toDouble())
        CGContextSetBlendMode(context, blend(paint.blendMode))
        val height = CGRectGetHeight(place)
        CGContextTranslateCTM(context, CGRectGetMinX(place), CGRectGetMinY(place) + height)
        CGContextScaleCTM(context, 1.0, -1.0)
        CGContextDrawImage(context, CGRectMake(0.0, 0.0, CGRectGetWidth(place), height), picture)
        CGContextRestoreGState(context)
        CGImageRelease(picture)
    }

    private fun blend(mode: BlendMode) = if (mode == BlendMode.Multiply) CGBlendMode.kCGBlendModeMultiply else CGBlendMode.kCGBlendModeNormal

    private fun box(left: Float, top: Float, right: Float, bottom: Float) =
        CGRectMake(left.toDouble(), top.toDouble(), (right - left).toDouble(), (bottom - top).toDouble())
}

/** The bitmap's pixels as a picture Core Graphics can keep; what has no see-through part is stored without one. */
private fun cgImage(bitmap: Bitmap, opaque: Boolean): CGImageRef? {
    val row = bitmap.width * 4
    val pixels = bitmap.readPixels(
        ImageInfo(bitmap.width, bitmap.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB), row,
    ) ?: return null
    val data = pixels.usePinned { CFDataCreate(null, it.addressOf(0).reinterpret(), pixels.size.toLong()) }
    val provider = CGDataProviderCreateWithCFData(data)
    val space = CGColorSpaceCreateDeviceRGB()
    val alpha = if (opaque) CGImageAlphaInfo.kCGImageAlphaNoneSkipLast else CGImageAlphaInfo.kCGImageAlphaPremultipliedLast
    val image = CGImageCreate(bitmap.width.toULong(), bitmap.height.toULong(), 8u, 32u, row.toULong(), space, alpha.value,
        provider, null, true, CGColorRenderingIntent.kCGRenderingIntentDefault)
    CGColorSpaceRelease(space)
    CGDataProviderRelease(provider)
    CFRelease(data)
    return image
}

/**
 * Laid out text written into a PDF as text: each line stands where the layout put it, in the font the
 * screen uses, and is as wide as it was measured.
 */
internal val PdfText: DrawText = { layout, topLeft ->
    drawIntoCanvas { canvas -> writeText((canvas as PdfCanvas).context, canvas, layout, topLeft) }
}

private fun writeText(context: CGContextRef, canvas: PdfCanvas, layout: TextLayoutResult, topLeft: Offset) {
    val style = layout.layoutInput.style
    val text = layout.layoutInput.text.text
    val font = systemFont(style.fontFamily, style.fontWeight ?: FontWeight.Normal, with(layout.layoutInput.density) { style.fontSize.toPx() })
    CGContextSaveGState(context)
    canvas.fillColor(style.color)
    // The page is drawn from its head down, letters from their foot up.
    CGContextSetTextMatrix(context, CGAffineTransformMake(1.0, 0.0, 0.0, -1.0, 0.0, 0.0))
    for (index in 0 until layout.lineCount) {
        val start = layout.getLineStart(index)
        val end = layout.getLineEnd(index, visibleEnd = true)
        if (end <= start) continue
        val words = text.substring(start, end)
        val letters = words.trimEnd()
        if (letters.isEmpty()) continue
        var line = textLine(letters, font, 0.0)
        // The two engines space some fonts by a hair differently; the line keeps the width it was laid out in.
        val measured = layout.getBoundingBox(start + letters.length - 1).right - layout.getLineLeft(index)
        val spare = (measured - CTLineGetTypographicBounds(line, null, null, null)) / letters.length
        val straight = layout.getParagraphDirection(start) == ResolvedTextDirection.Ltr
        val kern = if (straight && abs(spare) in 0.01..1.0 * layout.size.height) spare else 0.0
        // A text cut off at the last line it may have ends in dots, which the layout tells of only by stopping short.
        val cut = index == layout.lineCount - 1 && end < text.trimEnd().length
        if (kern != 0.0 || cut) {
            CFRelease(line)
            line = textLine(if (cut) "$words…" else letters, font, kern)
        }
        CGContextSetTextPosition(context, (topLeft.x + layout.getLineLeft(index)).toDouble(), (topLeft.y + layout.getLineBaseline(index)).toDouble())
        CTLineDraw(line, context)
        CFRelease(line)
    }
    CGContextRestoreGState(context)
}

private fun textLine(text: String, font: UIFont, kern: Double): CTLineRef? {
    val attributes = buildMap<Any?, Any?> {
        put(CFBridgingRelease(CFRetain(kCTFontAttributeName)), font)
        put(CFBridgingRelease(CFRetain(kCTForegroundColorFromContextAttributeName)), true)
        if (kern != 0.0) put(CFBridgingRelease(CFRetain(kCTKernAttributeName)), kern)
    }
    val string = CFBridgingRetain(NSAttributedString.create(string = text, attributes = attributes))
    @Suppress("UNCHECKED_CAST")
    return CTLineCreateWithAttributedString(string as CFAttributedStringRef?).also { CFRelease(string) }
}

private fun systemFont(family: FontFamily?, weight: FontWeight, size: Float): UIFont {
    val strength = when {
        weight.weight >= 600 -> UIFontWeightBold
        weight.weight >= 500 -> UIFontWeightMedium
        else -> UIFontWeightRegular
    }
    val plain = UIFont.systemFontOfSize(size.toDouble(), strength)
    if (family != FontFamily.Serif) return plain
    val serif = plain.fontDescriptor.fontDescriptorWithDesign(UIFontDescriptorSystemDesignSerif) ?: return plain
    return UIFont.fontWithDescriptor(serif, size.toDouble())
}
