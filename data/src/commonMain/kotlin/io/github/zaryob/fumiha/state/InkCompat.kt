package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.inkFields as inkFieldsOf

// The ink model now lives in :ink. These aliases and forwarders keep the state module's
// existing names and signatures working, so nothing persisted or dispatched changes.
typealias InkProjection = io.github.zaryob.fumiha.ink.InkProjection
typealias ReaderPenPreset = io.github.zaryob.fumiha.ink.ReaderPenPreset
typealias DemoStroke = io.github.zaryob.fumiha.ink.DemoStroke
typealias InkSnippet = io.github.zaryob.fumiha.ink.InkSnippet
typealias PageBox = io.github.zaryob.fumiha.ink.PageBox
typealias PdfTextWord = io.github.zaryob.fumiha.ink.PdfTextWord
typealias PdfTextLine = io.github.zaryob.fumiha.ink.PdfTextLine
typealias PdfTextBlock = io.github.zaryob.fumiha.ink.PdfTextBlock
typealias PdfTextLayout = io.github.zaryob.fumiha.ink.PdfTextLayout
typealias CircleHighlightSegment = io.github.zaryob.fumiha.ink.CircleHighlightSegment

const val PEN_SLOT_MIN = io.github.zaryob.fumiha.ink.PEN_SLOT_MIN
const val PEN_SLOT_DEFAULT = io.github.zaryob.fumiha.ink.PEN_SLOT_DEFAULT
const val PEN_SLOT_MAX = io.github.zaryob.fumiha.ink.PEN_SLOT_MAX
const val PEN_WIDTH_MIN = io.github.zaryob.fumiha.ink.PEN_WIDTH_MIN
const val PEN_WIDTH_MAX = io.github.zaryob.fumiha.ink.PEN_WIDTH_MAX

val penMarkTools get() = io.github.zaryob.fumiha.ink.penMarkTools
val readerPenTips get() = io.github.zaryob.fumiha.ink.readerPenTips
val penPalette16 get() = io.github.zaryob.fumiha.ink.penPalette16
val fountainPenNibs get() = io.github.zaryob.fumiha.ink.fountainPenNibs
val readerPenPresetKeys get() = io.github.zaryob.fumiha.ink.readerPenPresetKeys
val penPanelTools get() = io.github.zaryob.fumiha.ink.penPanelTools
val penShapes get() = io.github.zaryob.fumiha.ink.penShapes
val shapeLineStyles get() = io.github.zaryob.fumiha.ink.shapeLineStyles
val scribbleEraseTools get() = io.github.zaryob.fumiha.ink.scribbleEraseTools
val circleHighlightTools get() = io.github.zaryob.fumiha.ink.circleHighlightTools

fun DemoStroke.inkFields(): Map<String, Any> = this.inkFieldsOf()

fun isOnInkPaper(x: Float, y: Float): Boolean = io.github.zaryob.fumiha.ink.isOnInkPaper(x, y)
fun inkPaperExit(fromX: Float, fromY: Float, toX: Float, toY: Float): Pair<Float, Float> =
    io.github.zaryob.fumiha.ink.inkPaperExit(fromX, fromY, toX, toY)
fun inkSnippet(strokes: List<DemoStroke>): InkSnippet? = io.github.zaryob.fumiha.ink.inkSnippet(strokes)

fun penToolWidth(tool: String, width: Float): Float = io.github.zaryob.fumiha.ink.penToolWidth(tool, width)
/** The tools of the shapes panel; a notebook takes them as ordinary touches, never through a pen engine. */
val notebookShapeTools = setOf("shapes", "fill")
fun penShownWidth(tool: String, width: Float): Float = io.github.zaryob.fumiha.ink.penShownWidth(tool, width)
fun notebookInkColor(tool: String, hex: String): String = io.github.zaryob.fumiha.ink.notebookInkColor(tool, hex)
fun penEraserRadius(mode: String): Float = io.github.zaryob.fumiha.ink.penEraserRadius(mode)
fun penEraseMode(saved: String): String = io.github.zaryob.fumiha.ink.penEraseMode(saved)
fun parseDemoStroke(map: Map<*, *>): DemoStroke = io.github.zaryob.fumiha.ink.parseDemoStroke(map)
fun parseInkFieldsList(items: List<Any?>): List<DemoStroke> = io.github.zaryob.fumiha.ink.parseInkFieldsList(items)
fun snapLinearMarkPoints(points: List<Pair<Float, Float>>, tool: String): List<Pair<Float, Float>> =
    io.github.zaryob.fumiha.ink.snapLinearMarkPoints(points, tool)
fun defaultPenPreset(index: Int): ReaderPenPreset = io.github.zaryob.fumiha.ink.defaultPenPreset(index)
fun penWidthAtFraction(fraction: Float): Int = io.github.zaryob.fumiha.ink.penWidthAtFraction(fraction)
fun penWidthFraction(width: Int): Float = io.github.zaryob.fumiha.ink.penWidthFraction(width)
fun parseStrokePoints(pts: String): List<Pair<Float, Float>> = io.github.zaryob.fumiha.ink.parseStrokePoints(pts)
fun encodeStudyInk(strokes: List<DemoStroke>): String = io.github.zaryob.fumiha.ink.encodeStudyInk(strokes)
fun boundingBoxOfPoints(points: List<Pair<Float, Float>>): List<Float>? = io.github.zaryob.fumiha.ink.boundingBoxOfPoints(points)
fun findErasedStrokeIndices(strokes: List<DemoStroke>, eraserPoints: List<Pair<Float, Float>>, radius: Float): Set<Int> =
    io.github.zaryob.fumiha.ink.findErasedStrokeIndices(strokes, eraserPoints, radius)
fun eraserLoop(points: List<Pair<Float, Float>>): List<Pair<Float, Float>>? = io.github.zaryob.fumiha.ink.eraserLoop(points)
fun pointInLoop(x: Float, y: Float, loop: List<Pair<Float, Float>>): Boolean = io.github.zaryob.fumiha.ink.pointInLoop(x, y, loop)
fun eraseStrokesWithMode(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
    areaMode: Boolean,
    fillLoop: Boolean = true,
): List<DemoStroke> = io.github.zaryob.fumiha.ink.eraseStrokesWithMode(strokes, eraserPoints, radius, areaMode, fillLoop)
fun applyEraseInkAtPayload(before: List<Any?>, payload: String, defaultEraseMode: String): Pair<List<Any?>, Boolean> =
    io.github.zaryob.fumiha.ink.applyEraseInkAtPayload(before, payload, defaultEraseMode)
fun buildShapeStrokePoints(shape: String, start: Pair<Float, Float>, end: Pair<Float, Float>): List<Pair<Float, Float>> =
    io.github.zaryob.fumiha.ink.buildShapeStrokePoints(shape, start, end)
fun highlightMarkerColor(colorScreen: Boolean, highlightIndex: Int): String =
    io.github.zaryob.fumiha.ink.highlightMarkerColor(colorScreen, highlightIndex)
fun isScribbleEraseGesture(points: List<Pair<Float, Float>>): Boolean =
    io.github.zaryob.fumiha.ink.isScribbleEraseGesture(points)
fun findScribbleErasedIndices(
    strokes: List<DemoStroke>,
    scribblePoints: List<Pair<Float, Float>>,
    radius: Float = penEraserRadius("stroke"),
): Set<Int> = io.github.zaryob.fumiha.ink.findScribbleErasedIndices(strokes, scribblePoints, radius)
fun detectCircleHighlightLoop(points: List<Pair<Float, Float>>): List<Pair<Float, Float>>? =
    io.github.zaryob.fumiha.ink.detectCircleHighlightLoop(points)
fun findEnclosingClosedPolygon(strokes: List<DemoStroke>, tapX: Float, tapY: Float): List<Pair<Float, Float>>? =
    io.github.zaryob.fumiha.ink.findEnclosingClosedPolygon(strokes, tapX, tapY)
fun findTextBoxIndexAt(strokes: List<DemoStroke>, tapX: Float, tapY: Float): Int =
    io.github.zaryob.fumiha.ink.findTextBoxIndexAt(strokes, tapX, tapY)
fun orderPdfText(layout: PdfTextLayout): List<PdfTextBlock> = io.github.zaryob.fumiha.ink.orderPdfText(layout)
fun subdivideParagraphBox(paragraphText: List<String>, paragraphBox: PageBox): List<PdfTextLine> =
    io.github.zaryob.fumiha.ink.subdivideParagraphBox(paragraphText, paragraphBox)
fun snapMarkToPdfTextLines(
    samples: List<io.github.zaryob.fumiha.ink.InkSample>,
    tool: String,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<List<io.github.zaryob.fumiha.ink.InkSample>> =
    io.github.zaryob.fumiha.ink.snapMarkToPdfTextLines(samples, tool, projectionHeightInk, layout)
fun snapCircleToPdfTextLines(
    loopInk: List<Pair<Float, Float>>,
    projectionHeightInk: Float,
    layout: PdfTextLayout?,
): List<CircleHighlightSegment> =
    io.github.zaryob.fumiha.ink.snapCircleToPdfTextLines(loopInk, projectionHeightInk, layout)
fun parseEpubCircleHighlightStrokes(
    rawJsResult: String?,
    projection: InkProjection,
    color: String,
    density: Float,
): List<DemoStroke> =
    io.github.zaryob.fumiha.ink.parseEpubCircleHighlightStrokes(rawJsResult, projection, color, density)

fun isInkSheetBreak(stroke: Any?): Boolean = io.github.zaryob.fumiha.ink.isInkSheetBreak(stroke)

fun joinInkSheets(shared: List<Any?>, own: List<Any?>): List<Any?> = io.github.zaryob.fumiha.ink.joinInkSheets(shared, own)

fun splitInkSheets(joined: List<Any?>): Pair<List<Any?>, List<Any?>> = io.github.zaryob.fumiha.ink.splitInkSheets(joined)

fun joinInkParts(parts: List<List<Any?>>): List<Any?> = io.github.zaryob.fumiha.ink.joinInkParts(parts)

fun splitInkParts(joined: List<Any?>): List<List<Any?>> = io.github.zaryob.fumiha.ink.splitInkParts(joined)
