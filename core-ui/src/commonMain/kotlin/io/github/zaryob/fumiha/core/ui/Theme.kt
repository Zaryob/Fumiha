package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink: Color get() = currentLook.ink
val Paper: Color get() = currentLook.paper
val PaperLift: Color get() = currentLook.lift
val PaperTint: Color get() = currentLook.tint
val PaperDeep: Color get() = currentLook.deep
val InkSecondary: Color get() = currentLook.secondary
val InkTertiary: Color get() = currentLook.tertiary
val Hairline: Color get() = currentLook.hairline
val HairlineStrong: Color get() = currentLook.hairlineStrong
val HighlightAmber = Color(0xFFE4C680)
val HighlightSage = Color(0xFFA9C2A6)
val HighlightSlate = Color(0xFF9EB5C7)
val HighlightRose = Color(0xFFD6A8A0)
val DisabledInk: Color get() = InkTertiary
val LocalLabels = staticCompositionLocalOf { false }
val LocalLeftHand = staticCompositionLocalOf { false }
val LocalDispatch = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalOverlayBounds = staticCompositionLocalOf<(String, Rect?) -> Unit> { { _, _ -> } }

/**
 * The app's free-form notebook page, when it has one. The second argument says where it is shown:
 * "full" as its own screen, "split" beside the book, or "overlay" over the reader.
 */
val LocalNotebookPane = staticCompositionLocalOf<(@Composable (Modifier, String) -> Unit)?> { null }
val LocalCustomTemplateImageBitmap = staticCompositionLocalOf<(String) -> ImageBitmap?> { { null } }

private fun prototypeColorScheme() = lightColorScheme(
    primary = Ink, onPrimary = Paper,
    primaryContainer = PaperTint, onPrimaryContainer = Ink,
    secondary = Ink, onSecondary = Paper,
    secondaryContainer = PaperTint, onSecondaryContainer = Ink,
    tertiary = InkSecondary, onTertiary = Paper,
    tertiaryContainer = PaperDeep, onTertiaryContainer = Ink,
    background = Paper, onBackground = Ink,
    surface = PaperLift, onSurface = Ink,
    surfaceVariant = PaperTint, onSurfaceVariant = InkSecondary,
    surfaceTint = Ink,
    inverseSurface = Ink, inverseOnSurface = Paper, inversePrimary = Paper,
    error = Ink, onError = Paper,
    errorContainer = PaperDeep, onErrorContainer = Ink,
    outline = Ink, outlineVariant = Ink, scrim = Paper,
    surfaceBright = PaperLift, surfaceDim = PaperDeep,
    surfaceContainer = PaperTint, surfaceContainerHigh = PaperDeep,
    surfaceContainerHighest = PaperDeep, surfaceContainerLow = PaperLift, surfaceContainerLowest = Paper,
)

val ControlShape = RoundedCornerShape(8.dp)
val CardShape = RoundedCornerShape(12.dp)
val SheetTopShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
val PillShape = RoundedCornerShape(50)

private val PrototypeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = ControlShape,
    medium = CardShape,
    large = RoundedCornerShape(16.dp),
    extraLarge = PillShape,
)

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() = drawContent()
        }

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

/**
 * A row, a cover or a button of a bar goes one tone darker for as long as it is pressed, and is as
 * it was the moment it is let go: nothing fades in or out.
 */
private object PressTone : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource) { drawRect(PressedTone) }
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 1
}

/** On e-ink a button is black with white words for as long as it is pressed: one redraw as the finger comes down, one as it goes. */
internal object EInkPress : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource) { drawEInkPress() }
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 2
}

private class PressNode(private val interactions: InteractionSource, private val mark: DrawScope.() -> Unit) : Modifier.Node(), DrawModifierNode {
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            var held = 0
            interactions.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> held++
                    is PressInteraction.Release, is PressInteraction.Cancel -> held--
                }
                if ((held > 0) != pressed) {
                    pressed = held > 0
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) mark()
    }
}

/** How a row or a button shows that it is pressed: a tone darker, and black with white words on e-ink. */
@Composable
fun pressTone(): Indication? = if (LocalEInk.current) EInkPress else PressTone

/** The window's narrow side, the boundary [WindowLayout.isLargeScreen] keeps for these tablets. */
private const val LARGE_SCREEN_UI_SCALE = 1.15f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrototypeTheme(
    labels: Boolean,
    leftHand: Boolean,
    dispatch: (String) -> Unit,
    /** Whether anything may move; see [motionAllowed]. */
    motion: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 10-inch e-ink tablets are held further away and driven by pen or thumb: enlarge every
    // target and label together so controls match the 59 dp pitch of the device's own reader.
    val baseDensity = LocalDensity.current
    val largeScreen = LocalWindowLayout.current.isLargeScreen
    val density = if (largeScreen) {
        Density(baseDensity.density * LARGE_SCREEN_UI_SCALE, baseDensity.fontScale.coerceAtLeast(1f))
    } else baseDensity
    val look = currentLook
    MaterialTheme(colorScheme = remember(look) { prototypeColorScheme() }, shapes = PrototypeShapes) {
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalLabels provides labels,
            LocalLeftHand provides leftHand,
            LocalDispatch provides dispatch,
            LocalMotion provides motion,
            LocalContentColor provides Ink,
            LocalLayoutDirection provides LayoutDirection.Ltr,
            LocalRippleConfiguration provides null,
            LocalIndication provides NoIndication,
        ) {
            val own = ownFontFamily()
            CompositionLocalProvider(
                LocalUiFont provides (own ?: FontFamily.SansSerif),
                // Where the app's own face has no letters for the language, headings take the system's
                // sans with the rest.
                LocalTitleFont provides (own ?: FontFamily.SansSerif),
            ) {
                ProvideTextStyle(
                    if (own != null) prototypeBodyTextStyle().copy(fontFamily = own) else prototypeBodyTextStyle(),
                    content,
                )
            }
        }
    }
}

@Composable
fun MirroredRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) {
    val direction = if (LocalLeftHand.current) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Row(modifier, horizontalArrangement, verticalAlignment) {
            val scope = this
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                scope.content()
            }
        }
    }
}

@Composable
fun Modifier.action(action: String, enabled: Boolean = true, role: Role = Role.Button): Modifier {
    val dispatch = LocalDispatch.current
    return clickable(
        enabled = enabled,
        role = role,
        interactionSource = null,
        indication = pressTone(),
        onClick = { dispatch(action) },
    )
}

@Composable
fun Modifier.topRule(width: Dp = 1.dp, color: Color = ruleColour()): Modifier = drawBehind {
    drawRect(color = color, size = Size(size.width, width.toPx()))
}

/**
 * The upper edge of what rises from the foot of the screen over the page: a sheet, a menu, a bar.
 * On e-ink it is ruled off with a line; elsewhere it casts a soft shadow upwards.
 * Where it touches the edge of an iPhone's screen it lies on it to the very end.
 */
fun Modifier.risenEdge(width: Dp = 1.dp): Modifier = drawIntoEdges { reach ->
    if (castsShadow) drawRisen(reach) else drawRisenLine(width)
}

/**
 * The line that parts what has risen from the page on e-ink. It lies over the upper edge, where the
 * shadow would, so that no ground laid after it hides it.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRisenLine(width: Dp) {
    val thick = width.toPx()
    drawRect(Ink, androidx.compose.ui.geometry.Offset(0f, -thick), Size(size.width, thick))
}

/** The shadow over what has risen, and its paper on into the strips of the screen it [reach]es. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRisen(reach: EdgeReach) {
    if (reach.none) return drawRisenShadow()
    val from = androidx.compose.ui.geometry.Offset(-reach.left, -reach.top)
    val whole = Size(size.width + reach.left + reach.right, size.height + reach.top + reach.bottom)
    // What goes up behind the clock has nothing over it to cast a shadow on.
    if (reach.top == 0f) inset(-reach.left, 0f, -reach.right, 0f) { drawRisenShadow() }
    drawRect(Paper, from, whole)
}

/** The shadow over the upper edge of what lies on top; drawn above the bounds of what casts it. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRisenShadow() {
    val reach = 30.dp.toPx()
    val hair = 1.dp.toPx()
    drawRect(
        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
            // Faint and slow to gather, so a line of the page under it is dimmed and not cut.
            0f to Color.Transparent, 0.45f to Color(0x0515171C), 0.8f to Color(0x0D15171C), 1f to Color(0x1715171C), startY = -reach, endY = 0f,
        ),
        topLeft = androidx.compose.ui.geometry.Offset(0f, -reach), size = Size(size.width, reach),
    )
    drawRect(Color(0x1415171C), topLeft = androidx.compose.ui.geometry.Offset(0f, -hair), size = Size(size.width, hair))
}

@Composable
fun Modifier.bottomRule(width: Dp = 1.dp, color: Color = ruleColour()): Modifier = drawBehind {
    val px = width.toPx()
    drawRect(color = color, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - px), size = Size(size.width, px))
}

/** Prevents unconsumed background taps inside floating panels from reaching underlying page zones. */
fun Modifier.consumeBackgroundTaps(): Modifier = pointerInput(Unit) {
    detectTapGestures { }
}

/**
 * The ground behind a sheet or a window: it takes every touch, so none reaches what lies behind,
 * and tells of a tap, which puts the sheet away or gives the window its quiet answer.
 */
fun Modifier.outsideTap(onTap: () -> Unit): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    pointerInput(Unit) { detectTapGestures { tap() } }
}

/**
 * Registers this composable's root bounds with the nearest Onyx `TouchHelper` host so floating
 * toolbars and live cards become finger-clickable `excludeRect` regions when stylus scribble is active.
 * One [key] names one thing on screen: two registered under the same name take each other's place.
 * While it is not [settled], as when it is being dragged, the place it was last at rest is kept.
 */
fun Modifier.registerOverlayBounds(key: String, settled: Boolean = true): Modifier = composed {
    val report = LocalOverlayBounds.current
    val atRest by rememberUpdatedState(settled)
    DisposableEffect(key) {
        onDispose { report(key, null) }
    }
    onGloballyPositioned { coords ->
        if (coords.isAttached && atRest) report(key, coords.boundsInRoot())
    }
}
