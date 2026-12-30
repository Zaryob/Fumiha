package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.core.ui.LIT_BLINKS_MS
import androidx.compose.ui.graphics.toArgb
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.state.EPUB_MARK_NAME
import io.github.zaryob.fumiha.state.epubMarkName
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.html.HtmlDecorationTemplate

/**
 * EPUB marks the navigator has no built-in look for. Each is drawn as a box over the text, so the
 * line is painted as that box's background: through the middle for a strike, a wave along the foot.
 */
internal class EpubStrikeStyle() : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
    override fun equals(other: Any?) = other is EpubStrikeStyle
    override fun hashCode() = 1

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubStrikeStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubStrikeStyle()
            override fun newArray(size: Int) = arrayOfNulls<EpubStrikeStyle>(size)
        }
        const val ELEMENT = "<div class=\"fumiha-strike\"></div>"
        const val STYLESHEET =
            ".fumiha-strike{box-sizing:border-box;background:linear-gradient(transparent 52%,#000 52%,#000 60%,transparent 60%);}" +
                "$EPUB_NIGHT .fumiha-strike{filter:invert(1);}"
    }
}

internal class EpubWavyStyle() : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
    override fun equals(other: Any?) = other is EpubWavyStyle
    override fun hashCode() = 2

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubWavyStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubWavyStyle()
            override fun newArray(size: Int) = arrayOfNulls<EpubWavyStyle>(size)
        }
        const val ELEMENT = "<div class=\"fumiha-wavy\"></div>"
        const val STYLESHEET = ".fumiha-wavy{box-sizing:border-box;background:url(\"data:image/svg+xml;utf8," +
            "<svg xmlns='http://www.w3.org/2000/svg' width='8' height='4'>" +
            "<path d='M0 3 Q2 0 4 3 T8 3' fill='none' stroke='black' stroke-width='1'/></svg>\") repeat-x left bottom;}" +
            "$EPUB_NIGHT .fumiha-wavy{filter:invert(1);}"
    }
}

/**
 * A frame round the words of each line. It stands a little out from them, and is drawn as a shadow of
 * full strength inside its box: in night colours the EPUB engine gives every border the colour of the words.
 */
internal class EpubBoxStyle(val tint: Int) : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = dest.writeInt(tint)
    override fun equals(other: Any?) = other is EpubBoxStyle && other.tint == tint
    override fun hashCode() = tint

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubBoxStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubBoxStyle(source.readInt())
            override fun newArray(size: Int) = arrayOfNulls<EpubBoxStyle>(size)
        }

        fun element(tint: Int): String =
            "<div class=\"fumiha-box\" style=\"--fumiha-frame:#%06X\"></div>".format(tint and 0xFFFFFF)

        const val STYLESHEET = ".fumiha-box{box-sizing:border-box;}" +
            ".fumiha-box::before{content:\"\";position:absolute;top:0;bottom:0;left:-2px;right:-2px;" +
            "box-shadow:inset 0 0 0 2px var(--fumiha-frame);}"
    }
}

/**
 * A highlight in an EPUB, drawn as the reader's marker is on a book page: a solid tint multiplied
 * onto the text, line box by line box. The EPUB engine's own highlight pads each box, rounds its corners
 * and lays a third-strength tint, so neighbouring boxes overlapped into darker seams and the
 * colour came out as an uneven wash on E Ink.
 */
internal class EpubHighlightStyle(val tint: Int, val greyTone: Int = -1) : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) {
        dest.writeInt(tint)
        dest.writeInt(greyTone)
    }
    override fun equals(other: Any?) = other is EpubHighlightStyle && other.tint == tint && other.greyTone == greyTone
    override fun hashCode() = 31 * tint + greyTone

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubHighlightStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubHighlightStyle(source.readInt(), source.readInt())
            override fun newArray(size: Int) = arrayOfNulls<EpubHighlightStyle>(size)
        }

        fun element(decoration: org.readium.r2.navigator.Decoration): String {
            val style = decoration.style as? EpubHighlightStyle
            val tint = style?.tint ?: GRAY
            val toneClass = if (style != null && style.greyTone in 0..3) " fumiha-hl-grey-${style.greyTone}" else ""
            // A gradient of one colour: in night colours the EPUB engine makes every background colour see-through.
            return "<div class=\"fumiha-highlight$toneClass\" style=\"background-image:linear-gradient(#%1$06X,#%1$06X)\"></div>".format(tint and 0xFFFFFF)
        }

        // Multiplied onto a black page every colour is black. There it lights the ground and leaves the letters.
        const val STYLESHEET = ".fumiha-highlight{box-sizing:border-box;mix-blend-mode:multiply;}" +
            ".fumiha-hl-grey-0{border-bottom:1px solid #111;}" +
            ".fumiha-hl-grey-1{border-bottom:1.5px dashed #111;}" +
            ".fumiha-hl-grey-2{border-bottom:2px solid #111;}" +
            ".fumiha-hl-grey-3{border-bottom:3px solid #111;}" +
            "$EPUB_NIGHT .fumiha-highlight{mix-blend-mode:lighten;filter:brightness(.45) saturate(1.6);}"

        /** The swatches as they look laid over white paper; multiplied, the text under them stays black. */
        const val GRAY = 0xFFCFCFCF.toInt()
        const val YELLOW = 0xFFF0D98F.toInt()
        const val BLUE = 0xFFB4C6D9.toInt()
        const val GREEN = 0xFFB9CDBF.toInt()
        const val PINK = 0xFFE0BCCB.toInt()
    }
}

/** Words just gone to: a grey over them and their own marks, which goes by itself. */
internal class EpubLitStyle(val blinks: Boolean) : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = dest.writeInt(if (blinks) 1 else 0)
    override fun equals(other: Any?) = other is EpubLitStyle && other.blinks == blinks
    override fun hashCode() = blinks.hashCode()

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubLitStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubLitStyle(source.readInt() == 1)
            override fun newArray(size: Int) = arrayOfNulls<EpubLitStyle>(size)
        }

        fun element(decoration: org.readium.r2.navigator.Decoration): String {
            val still = (decoration.style as? EpubLitStyle)?.blinks != true
            return "<div class=\"fumiha-lit${if (still) " fumiha-lit-still" else ""}\" " +
                "style=\"background-image:linear-gradient(rgba(128,128,128,.5),rgba(128,128,128,.5))\"></div>"
        }

        const val STYLESHEET = "@keyframes fumiha-lit{0%,100%{opacity:0}40%{opacity:1}}" +
            ".fumiha-lit{box-sizing:border-box;pointer-events:none;opacity:0;mix-blend-mode:multiply;" +
            "animation:fumiha-lit ${LIT_BLINKS_MS / 2}ms ease-in-out 2;}" +
            ".fumiha-lit-still{opacity:1;animation:none;}" +
            // Multiplied, the letters stay as dark as they were; on a black page there is nothing to multiply.
            "$EPUB_NIGHT .fumiha-lit{mix-blend-mode:normal;}"
    }
}

/**
 * A small dot at the top corner of a saved mark whose words carry a note, so the note is found on
 * the page. It is one element round all the words, not one for each line.
 */
internal class EpubNoteStyle : org.readium.r2.navigator.Decoration.Style {
    override fun describeContents() = 0
    override fun writeToParcel(dest: android.os.Parcel, flags: Int) = Unit
    override fun equals(other: Any?) = other is EpubNoteStyle
    override fun hashCode() = 3

    companion object {
        @JvmField val CREATOR = object : android.os.Parcelable.Creator<EpubNoteStyle> {
            override fun createFromParcel(source: android.os.Parcel) = EpubNoteStyle()
            override fun newArray(size: Int) = arrayOfNulls<EpubNoteStyle>(size)
        }
        const val ELEMENT = "<div class=\"fumiha-note\"></div>"
        const val STYLESHEET = ".fumiha-note{box-sizing:border-box;pointer-events:none;}" +
            ".fumiha-note::after{content:\"\";position:absolute;right:-8px;top:-4px;width:6px;height:6px;border-radius:50%;background:#000;}" +
            "$EPUB_NIGHT .fumiha-note::after{background:#fff;}"
    }
}

/** An EPUB page in night colours, as the EPUB engine marks it on the page itself. */
private const val EPUB_NIGHT = ":root[style*='readium-night-on']"

/** How a saved mark is shown in an EPUB. */
internal fun ReaderAnnotation.epubStyle(color: Boolean, night: Boolean = false): org.readium.r2.navigator.Decoration.Style = when (style) {
    "strike" -> EpubStrikeStyle()
    "wavy" -> EpubWavyStyle()
    "box" -> EpubBoxStyle(io.github.zaryob.fumiha.core.ui.boxMarkColour(colorIndex, color, night).toArgb())
    "underline" -> org.readium.r2.navigator.Decoration.Style.Underline(if (night) android.graphics.Color.WHITE else android.graphics.Color.BLACK)
    else -> EpubHighlightStyle(
        // On a night page the stylesheet darkens what is laid here, so the grey is made lighter by as much.
        tint = if (highlightsInGrey) highlightGrey(colorIndex, night).let { grey ->
            if (night) (grey.red / .45f).let { androidx.compose.ui.graphics.Color(it, it, it) } else grey
        }.toArgb()
        else if (color && colorIndex in 0..3) when (colorIndex) {
            1 -> EpubHighlightStyle.BLUE
            3 -> EpubHighlightStyle.PINK
            2 -> EpubHighlightStyle.GREEN
            else -> EpubHighlightStyle.YELLOW
        } else EpubHighlightStyle.GRAY,
        greyTone = if (highlightsInGrey) colorIndex.coerceIn(0, 3) else -1,
    )
}

/** Tells the EPUB engine how the marks it has no look of its own for are drawn. */
internal fun EpubNavigatorFragment.Configuration.drawOwnMarks() {
    val boxes = HtmlDecorationTemplate.Layout.BOXES
    val wrap = HtmlDecorationTemplate.Width.WRAP
    decorationTemplates.set(EpubStrikeStyle::class, HtmlDecorationTemplate(
        boxes, wrap, { it.named(EpubStrikeStyle.ELEMENT) }, EpubStrikeStyle.STYLESHEET))
    decorationTemplates.set(EpubWavyStyle::class, HtmlDecorationTemplate(
        boxes, wrap, { it.named(EpubWavyStyle.ELEMENT) }, EpubWavyStyle.STYLESHEET))
    decorationTemplates.set(EpubBoxStyle::class, HtmlDecorationTemplate(
        boxes, wrap, { it.named(EpubBoxStyle.element((it.style as? EpubBoxStyle)?.tint ?: 0)) }, EpubBoxStyle.STYLESHEET))
    decorationTemplates.set(EpubHighlightStyle::class, HtmlDecorationTemplate(
        boxes, wrap, { it.named(EpubHighlightStyle.element(it)) }, EpubHighlightStyle.STYLESHEET))
    decorationTemplates.set(EpubLitStyle::class, HtmlDecorationTemplate(
        boxes, wrap, EpubLitStyle::element, EpubLitStyle.STYLESHEET))
    decorationTemplates.set(EpubNoteStyle::class, HtmlDecorationTemplate(
        HtmlDecorationTemplate.Layout.BOUNDS, wrap, { it.named(EpubNoteStyle.ELEMENT) }, EpubNoteStyle.STYLESHEET))
    // The engine draws an underline itself; it only gets the mark's name.
    val underline = org.readium.r2.navigator.Decoration.Style.Underline::class
    decorationTemplates[underline]?.let { own ->
        decorationTemplates.set(underline, own.copy(element = { it.named(own.element(it)) }))
    }
}

/** [element] with the mark's name on it, by which the page finds the boxes of a mark just made. */
private fun org.readium.r2.navigator.Decoration.named(element: String): String = nameEpubMark(element, id)

internal fun nameEpubMark(element: String, id: String): String {
    val name = epubMarkName(id) ?: return element
    return FIRST_TAG.replaceFirst(element, "$1 $EPUB_MARK_NAME=\"$name\"")
}

private val FIRST_TAG = Regex("(<[a-zA-Z]+)")
