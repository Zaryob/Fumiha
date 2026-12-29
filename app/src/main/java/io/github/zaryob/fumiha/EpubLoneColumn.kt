package io.github.zaryob.fumiha

import android.webkit.WebView
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.parseStrokePoints
import java.net.URLDecoder
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * A chapter often ends in the first of the two columns of a page. On a tablet that column is then
 * shown in the middle of the page; on e-ink it stays where the page has it. The page is not laid out again: its chapter's view is drawn
 * to the side as it is, and the handwriting's paper with it (see ReadingModel.epubPaper), so every
 * line keeps its breaks, and marks, selection and handwriting stay on their words.
 */

/**
 * Whether a lone column may be moved at all: on a [tablet] lying across, in two columns. A screen
 * that folds keeps its text to one side, where no line lies on the fold.
 */
internal fun loneColumnMoves(tablet: Boolean, landscape: Boolean, twoColumns: Boolean, window: WindowLayout): Boolean =
    tablet && landscape && twoColumns && window.fold == null && window.folds.isEmpty()

/**
 * How far, in pixels, the first column of a page [width] wide lies from the middle. The two columns
 * and the room about them halve the page evenly, so the middle of the first is a quarter across.
 */
internal fun loneColumnShift(width: Int): Int = (width / 4f).roundToInt()

/**
 * Whether handwriting would be pushed off the page with the empty half: [strokes] hold points, in the
 * page's ink units, that lie further right than the moved page reaches.
 */
internal fun loneColumnHidesInk(strokes: List<Any?>): Boolean = strokes.any { stroke ->
    val points = (stroke as? Map<*, *>)?.get("pts") as? String ?: return@any false
    parseStrokePoints(points).any { (x, _) -> x > READER_INK_WIDTH * 0.75f }
}

/** What a chapter's page answered: its file, its last screen from 0, and whether only the first column of that holds anything. */
internal data class LoneColumnAnswer(val path: String, val last: Int, val lone: Boolean) {
    /** Whether this is the chapter the book calls [file]. */
    fun speaksFor(file: String): Boolean = chapterIs(path, file)
}

/** Whether the page at [path] is the chapter the book calls [file]. */
internal fun chapterIs(path: String, file: String): Boolean {
    fun plain(text: String) = runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)
    return plain(path).endsWith("/" + plain(file).removePrefix("/"))
}

/** Reads the text [EPUB_LONE_COLUMN_SCRIPT] answered; null while the page is still being laid out. */
internal fun parseLoneColumn(answer: String?): LoneColumnAnswer? {
    val parts = answer?.split('\n') ?: return null
    if (parts.size != 3) return null
    return LoneColumnAnswer(parts[0], parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null, parts[2] == "lone")
}

/**
 * Asks a chapter what its last screen holds. Anything that reaches past the middle of that screen,
 * be it one line, a picture or a rule, makes it a page of two columns. The empty column the engine
 * adds to fill the last screen holds a zero-width letter and counts for nothing. Chapters that run
 * from right to left or in vertical lines are never moved.
 */
internal val EPUB_LONE_COLUMN_SCRIPT = """
(function(){
  var d=document.scrollingElement||document.documentElement,b=document.body,w=window.innerWidth;
  if(!d||!b||!w||document.readyState!=='complete'||(document.fonts&&document.fonts.status==='loading'))return 'wait';
  if(Array.prototype.some.call(document.images,function(i){return !i.complete&&i.loading!=='lazy';}))return 'wait';
  var last=Math.max(1,Math.round(d.scrollWidth/w))-1;
  function say(what){return [location.pathname,last,what].join('\n');}
  var s=getComputedStyle(b),r=getComputedStyle(document.documentElement);
  if(window.__fumihaPages||s.direction==='rtl'||r.direction==='rtl'||s.writingMode!=='horizontal-tb'||parseInt(r.columnCount)!==2)return say('both');
  var head=last*w-d.scrollLeft,middle=head+w/2,first=false,second=false;
  function look(rects){
    var here=false;
    for(var i=0;i<rects.length;i++){
      var q=rects[i];
      if(q.width<=0||q.height<=0||q.right<=head+1)continue;
      here=true;
      if(q.right>middle+1)second=true;else first=true;
    }
    return here;
  }
  Array.prototype.forEach.call(b.querySelectorAll('img,svg,video,canvas,hr,table,math,iframe,object,input,button'),function(e){look(e.getClientRects());});
  // The text is read from its end; once a good many pieces lie on earlier screens, so does the rest.
  var walker=document.createTreeWalker(b,NodeFilter.SHOW_TEXT),nodes=[],node,range=document.createRange(),before=0;
  while((node=walker.nextNode()))if(/[^\s\u200B\u00AD\uFEFF]/.test(node.data))nodes.push(node);
  for(var i=nodes.length-1;i>=0&&!second&&before<40;i--){
    range.selectNodeContents(nodes[i]);
    if(!look(range.getClientRects()))before++;
  }
  return say(first&&!second?'lone':'both');
})();
""".trim()

/**
 * Keeps each chapter's view where its page belongs: to the side while it shows a last screen with a
 * lone column, else in its place. Asked before every drawing, so the page moves in the same frame
 * in which it is turned.
 */
internal class EpubColumnPlacer(private val shiftOf: (path: LoneColumnAnswer, screen: Int, width: Int) -> Int) {
    private val answers = WeakHashMap<WebView, LoneColumnAnswer>()

    val known: Collection<LoneColumnAnswer> get() = answers.values

    fun answered(view: WebView, answer: LoneColumnAnswer) {
        answers[view] = answer
    }

    /** The chapters are being laid out anew: what they said no longer holds. */
    fun forget() = answers.clear()

    fun place(chapters: List<WebView>) {
        for (chapter in chapters) {
            val answer = answers[chapter]
            val width = chapter.width
            val shift = if (answer == null || width <= 0) 0 else {
                shiftOf(answer, (abs(chapter.scrollX) + width / 2) / width, width)
            }
            if (chapter.translationX != shift.toFloat()) chapter.translationX = shift.toFloat()
        }
    }
}
