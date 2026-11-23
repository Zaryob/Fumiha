package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color.Black
val Paper = Color.White
val DisabledInk = Color(0xFF8A8A8A)
val LocalLabels = staticCompositionLocalOf { false }
val LocalLeftHand = staticCompositionLocalOf { false }
val LocalDispatch = staticCompositionLocalOf<(String) -> Unit> { {} }

private val PrototypeColorScheme = lightColorScheme(
    primary = Ink, onPrimary = Paper,
    primaryContainer = Paper, onPrimaryContainer = Ink,
    secondary = Ink, onSecondary = Paper,
    secondaryContainer = Paper, onSecondaryContainer = Ink,
    tertiary = Ink, onTertiary = Paper,
    tertiaryContainer = Paper, onTertiaryContainer = Ink,
    background = Paper, onBackground = Ink,
    surface = Paper, onSurface = Ink,
    surfaceVariant = Paper, onSurfaceVariant = Ink,
    surfaceTint = Ink,
    inverseSurface = Ink, inverseOnSurface = Paper, inversePrimary = Paper,
    error = Ink, onError = Paper,
    errorContainer = Paper, onErrorContainer = Ink,
    outline = Ink, outlineVariant = Ink, scrim = Paper,
    surfaceBright = Paper, surfaceDim = Paper,
    surfaceContainer = Paper, surfaceContainerHigh = Paper,
    surfaceContainerHighest = Paper, surfaceContainerLow = Paper, surfaceContainerLowest = Paper,
)

private val Square = RoundedCornerShape(0.dp)
private val PrototypeShapes = Shapes(
    extraSmall = Square,
    small = Square,
    medium = Square,
    large = Square,
    extraLarge = Square,
)

private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() = drawContent()
        }

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrototypeTheme(
    labels: Boolean,
    leftHand: Boolean,
    dispatch: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    MaterialTheme(colorScheme = PrototypeColorScheme, shapes = PrototypeShapes) {
        CompositionLocalProvider(
            LocalLabels provides labels,
            LocalLeftHand provides leftHand,
            LocalDispatch provides dispatch,
            LocalContentColor provides Ink,
            LocalLayoutDirection provides LayoutDirection.Ltr,
            LocalRippleConfiguration provides null,
            LocalIndication provides NoIndication,
        ) {
            ProvideTextStyle(
                TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                content,
            )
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
        indication = null,
        onClick = { dispatch(action) },
    )
}

fun Modifier.topRule(width: Dp = 2.dp, color: Color = Ink): Modifier = drawBehind {
    drawRect(color = color, size = Size(size.width, width.toPx()))
}
