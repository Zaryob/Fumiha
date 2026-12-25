@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.Paper
import kotlinx.cinterop.ObjCAction
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSAttributedString
import platform.Foundation.NSSelectorFromString
import platform.Foundation.create
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventEditingChanged
import platform.UIKit.UIFont
import platform.UIKit.UIReturnKeyType
import platform.UIKit.UITextBorderStyle
import platform.UIKit.UITextField
import platform.UIKit.UITextFieldDelegateProtocol
import platform.UIKit.UITextSpellCheckingType
import platform.UIKit.setAccessibilityLabel
import platform.darwin.NSObject

/**
 * The system's text field: an Apple Pencil writes into it by hand, and it has the menus, the
 * selection and the keyboard's own tools of any other app.
 */
@Composable
internal actual fun NameInput(
    name: String, onName: (String) -> Unit, label: String, tag: String, focused: Boolean, onDone: () -> Unit, modifier: Modifier,
) {
    val typing = remember { NameTyping() }
    typing.onName = onName
    typing.onDone = onDone
    UIKitView(
        factory = {
            NameField(focused).apply {
                text = name
                font = UIFont.systemFontOfSize(16.0)
                textColor = Ink.native()
                tintColor = Ink.native()
                backgroundColor = Paper.native()
                borderStyle = UITextBorderStyle.UITextBorderStyleNone
                returnKeyType = UIReturnKeyType.UIReturnKeyDone
                // A name is no dictionary word: marked as misspelt, it was picked whole by every tap.
                spellCheckingType = UITextSpellCheckingType.UITextSpellCheckingTypeNo
                delegate = typing
                addTarget(typing, NSSelectorFromString("changed:"), UIControlEventEditingChanged)
            }
        },
        modifier = modifier.height(44.dp).testTag(tag),
        update = { field ->
            field.setAccessibilityLabel(label)
            field.attributedPlaceholder = NSAttributedString.create(label, mapOf<Any?, Any?>(NSForegroundColorAttributeName to InkSecondary.native()))
            // Letters still being put together by a keyboard, as in Japanese, are not to be touched.
            if (field.markedTextRange == null && field.text.orEmpty() != name) field.text = name
        },
        properties = UIKitInteropProperties(interactionMode = UIKitInteropInteractionMode.NonCooperative, isNativeAccessibilityEnabled = true),
    )
}

/** Asks for the keyboard once it is on screen, where [wanted] says so: before that nobody would hear. */
private class NameField(private val wanted: Boolean) : UITextField(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private var asked = false

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        if (!wanted || asked || window == null) return
        asked = true
        becomeFirstResponder()
    }
}

private class NameTyping : NSObject(), UITextFieldDelegateProtocol {
    var onName: (String) -> Unit = {}
    var onDone: () -> Unit = {}

    @ObjCAction
    fun changed(field: UITextField) {
        if (field.markedTextRange != null) return
        val typed = field.text.orEmpty()
        val kept = typed.take(NOTEBOOK_NAME_LENGTH)
        if (kept != typed) field.text = kept
        onName(kept)
    }

    override fun textFieldShouldReturn(textField: UITextField): Boolean {
        changed(textField)
        textField.resignFirstResponder()
        onDone()
        return true
    }
}

private fun Color.native(): UIColor =
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())
