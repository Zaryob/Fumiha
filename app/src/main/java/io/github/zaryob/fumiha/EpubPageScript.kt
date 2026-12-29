package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.EPUB_SILENT_TAGS
import io.github.zaryob.fumiha.state.EPUB_SWEEP_JS
import io.github.zaryob.fumiha.state.EPUB_TEXT_JS
import io.github.zaryob.fumiha.state.EPUB_INK_SNIPPET
import io.github.zaryob.fumiha.state.EpubInkAnchor
import io.github.zaryob.fumiha.state.InkNoteBox
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import org.json.JSONObject

/**
 * What the reader adds to an EPUB page: it keeps marks on their words, and underlines the sentence
 * being read aloud.
 *
 * The EPUB engine works out where a mark lies once and again only when the page's body changes size. In
 * pages the body keeps its size while the words move, as when a font arrives late or the type is
 * changed, and the marks were left where the words had been until the page was turned. Here they are
 * laid out again after each of those.
 *
 * The sentence is underlined by the page itself over exactly its own characters. Drawn as a mark
 * it was a box over each line it touched, found by a search that could stop a line too far, and it
 * had to send the book to its place for every sentence, which redrew the whole screen.
 */
/**
 * Asks a book page which screen of its chapter it shows, counted from 0, or -1 when it cannot say.
 * The pages of a chapter lie side by side (or, written top to bottom, one under another), one
 * window apart.
 */
internal const val EPUB_SCREEN_SCRIPT =
    "(function(){var d=document.scrollingElement||document.documentElement,w=window.innerWidth,h=window.innerHeight;" +
        "if(!d||!w||!h)return -1;" +
        "return Math.round(Math.abs(d.scrollLeft)/w)+Math.round(Math.abs(d.scrollTop)/h);})()"

/** How many screens the chapter in view is laid out in, counted as [EPUB_SCREEN_SCRIPT] counts them. */
internal const val EPUB_SCREENS_SCRIPT =
    "(function(){var d=document.scrollingElement||document.documentElement,w=window.innerWidth;" +
        "if(!d||!w||!document.body)return -1;return Math.max(1,Math.round(d.scrollWidth/w));})()"

/** How often a chapter being brought in is asked where a stroke's text is, and how long between. */
internal const val INK_GO_ASKS = 25
internal const val INK_GO_AGAIN_MS = 160L

/**
 * Whether the page has to be asked again which screen it shows: it has not [answered], or the
 * engine has since [counted] another screen for the same place.
 */
internal fun epubScreenAskedAgain(answered: Int?, counted: Int?): Boolean =
    answered == null || (counted != null && counted != answered)

/** How long the sheet named ahead of a turn stands without the book saying where it is. */
internal const val EPUB_AHEAD_MS = 1_500L
/** How often a page that could not yet say its screen is asked again, and how long between. */
internal const val EPUB_SCREEN_ATTEMPTS = 8
internal const val EPUB_SCREEN_RETRY_MS = 350L
/** A page busy laying itself out answers late; after this long its ink is shown as it was before. */
internal const val EPUB_SCREEN_WAIT_MS = 15_000L

/** How long a new layout is given before its screens are counted again, so the row is not a step behind. */
internal const val EPUB_SCREENS_SETTLE_MS = 600L

/** How long between the further counts that catch an engine still re-counting after a new layout. */
internal const val EPUB_SCREENS_RETRY_MS = 700L

/**
 * A chapter's text as the reader counts its letters: white space folded, soft hyphens and what is
 * not read aloud left out, with the node and the offset each letter came from.
 */
private val EPUB_LETTERS_JS = """
  $EPUB_TEXT_JS
  function letters(selector){
    var root=null;
    try{root=selector?document.querySelector(selector):document.body;}catch(e){}
    if(!root)return null;
    var text='',nodes=[],offsets=[],space=true;
    var walker=texts(root),node;
    while((node=walker.nextNode())){
      var data=node.data;
      for(var i=0;i<data.length;i++){
        var c=data.charAt(i);
        if(c==='­')continue;
        if(/\s/.test(c)){if(space)continue;space=true;c=' ';}else space=false;
        text+=c;nodes.push(node);offsets.push(i);
      }
    }
    return {text:text,nodes:nodes,offsets:offsets};
  }
""".trim()

internal val EPUB_PAGE_SCRIPT = EPUB_SWEEP_JS + """
(function(){
  if(window.__fumiha){window.__fumiha.settle();return;}
  var F=window.__fumiha={};
  var waiting=false;
  F.settle=function(){
    if(waiting)return; waiting=true;
    requestAnimationFrame(function(){requestAnimationFrame(function(){
      waiting=false;
      if(!window.readium||!readium.getDecorations)return;
      ['marks','focus'].forEach(function(g){readium.getDecorations(g).requestLayout();});
    });});
  };
  F.quiet=function(){if(window.CSS&&CSS.highlights&&window.Highlight)window.__fumihaSweep.quiet();};
  $EPUB_LETTERS_JS
  // A book of vertical lines cuts its own pages, narrower than the screen and laid right to left.
  function onPage(r){
    var pages=window.__fumihaPages;
    if(pages)return pages.side(r)===0;
    return r.left>=-1&&r.left<window.innerWidth-1&&r.bottom>0&&r.top<window.innerHeight-1;
  }
  F.firstSeen=function(selector){
    var all=letters(selector);
    if(!all)return 0;
    var range=document.createRange();
    for(var i=0;i<all.text.length;i++){
      if(all.text.charAt(i)===' '||(i>0&&all.text.charAt(i-1)!==' '))continue;
      range.setStart(all.nodes[i],all.offsets[i]);range.setEnd(all.nodes[i],all.offsets[i]+1);
      var r=range.getClientRects()[0];
      if(r&&onPage(r))return i;
    }
    return 0;
  };
  // With flows the line under the sentence before passes over to this one, once its page is shown.
  F.speak=function(selector,sentence,hint,offset,flows){
    var all=letters(selector);
    if(!all)return 'missing';
    var text=all.text,nodes=all.nodes,offsets=all.offsets;
    var wanted=sentence.replace(/­/g,'').replace(/\s+/g,' ').trim();
    if(!wanted)return 'missing';
    var best=-1,at=text.indexOf(wanted);
    while(at>=0){if(best<0||Math.abs(at-hint)<Math.abs(best-hint))best=at;at=text.indexOf(wanted,at+1);}
    if(best<0)return 'missing';
    var last=best+wanted.length-1;
    var range=document.createRange();
    range.setStart(nodes[best],offsets[best]);
    range.setEnd(nodes[last],offsets[last]+1);
    var lines=window.CSS&&CSS.highlights&&window.Highlight;
    if(lines){
      if(!document.getElementById('fumiha-speech-style')){
        var style=document.createElement('style');style.id='fumiha-speech-style';
        style.textContent='::highlight(fumiha-speech){text-decoration:underline 3px;text-underline-offset:0.22em;}';
        document.head.appendChild(style);
      }
      if(!flows)window.__fumihaSweep.line(range,false);
    }
    function rect(i){
      var point=document.createRange();
      point.setStart(nodes[i],offsets[i]);point.setEnd(nodes[i],offsets[i]+1);
      return point.getClientRects()[0];
    }
    var here=Math.min(last,best+offset),r=rect(here);
    if(!r){if(lines)window.__fumihaSweep.line(range,false);return 'missing';}
    if(!onPage(r)){
      if(window.__fumihaPages)return window.__fumihaPages.side(r)>0?'forward':'backward';
      var rtl=getComputedStyle(document.documentElement).direction==='rtl';
      var ahead=r.top>=window.innerHeight-1||(rtl?r.left< -1:r.left>=window.innerWidth-1);
      return ahead?'forward':'backward';
    }
    if(lines&&flows)window.__fumihaSweep.line(range,true);
    var end=rect(last);
    if(!end||onPage(end))return 'shown';
    // A sentence can span several columns. Find the first character beyond the current screen.
    var lo=here,hi=last;
    while(hi-lo>1){
      var mid=(lo+hi)>>1,m=rect(mid);
      if(m&&onPage(m))lo=mid;else hi=mid;
    }
    // Whitespace beside a page marker can collapse to a range without a rectangle.
    // Follow the next visible word when the voice reaches this column.
    while(hi<last&&text.charAt(hi)===' ')hi++;
    return 'next:'+(hi-best);
  };
  if(document.fonts){
    document.fonts.ready.then(F.settle);
    document.fonts.addEventListener('loadingdone',F.settle);
  }
  Array.prototype.forEach.call(document.images,function(i){if(!i.complete)i.addEventListener('load',F.settle);});
  new MutationObserver(F.settle).observe(document.documentElement,{attributes:true,attributeFilter:['style','class','dir']});
  window.addEventListener('resize',F.settle);
  F.settle();
})();
""".trimIndent()

/** Answers how many milliseconds ago the page's selection last changed, or -1, and whether any words are picked now. */
internal const val EPUB_SELECTION_CHANGING_SCRIPT = "(function(){var w=window,s=w.getSelection();" +
    "if(!w.__fumihaPicked){w.__fumihaPicked=1;document.addEventListener('selectionchange',function(){w.__fumihaPicked=Date.now();});}" +
    "return [w.__fumihaPicked>1?Date.now()-w.__fumihaPicked:-1,!!(s&&s.rangeCount&&!s.isCollapsed)];})()"

/** A selection that has not changed for this many milliseconds is held still. */
private const val EPUB_DRAG_STILL_MS = 300L

/**
 * Whether the [answer] of [EPUB_SELECTION_CHANGING_SCRIPT] says that an end of the picked words is being
 * dragged. A tap on the page changes the selection too, by letting the words go: that is no drag.
 */
internal fun epubSelectionDragged(answer: String?): Boolean {
    val (since, picked) = epubSelectionSaid(answer) ?: return false
    return picked && since in 0 until EPUB_DRAG_STILL_MS
}

/**
 * Whether a tap on the page has let the picked words go, by the same [answer]: the finger of the last
 * whole [tap] came down after the words were picked, at [pickedAt], and no words are picked any more.
 * While a handle is dragged the words stay picked, and a finger still held down may be picking others.
 */
internal fun epubTapLetGo(tap: Long?, pickedAt: Long, answer: String?): Boolean =
    tap != null && tap >= pickedAt && epubSelectionSaid(answer)?.second == false

/** The two things [EPUB_SELECTION_CHANGING_SCRIPT] answers, or null where the page did not. */
private fun epubSelectionSaid(answer: String?): Pair<Long, Boolean>? {
    val (since, picked) = answer?.trim('[', ']')?.split(',')?.takeIf { it.size == 2 } ?: return null
    return (since.trim().toLongOrNull() ?: return null) to (picked.trim().toBooleanStrictOrNull() ?: return null)
}

/**
 * Answers the letters the reader picked and the ones that follow them in the same block, both without
 * furigana. Japanese is written without spaces, so a word's ending often lies just past the pick.
 */
internal val EPUB_PICKED_SCRIPT = """
    (function(){
    var s=window.getSelection();
    if(!s||!s.rangeCount||s.isCollapsed)return null;
    var r=s.getRangeAt(0);
    var aid=/^(?:$EPUB_SILENT_TAGS)$/i;
    function block(n){
      var e=n.nodeType===1?n:n.parentElement;
      while(e&&e!==document.body&&/^(?:inline|ruby|contents)/.test(getComputedStyle(e).display))e=e.parentElement;
      return e||document.body;
    }
    var home=block(r.endContainer),root=block(r.commonAncestorContainer);
    var w=document.createTreeWalker(root,NodeFilter.SHOW_TEXT|NodeFilter.SHOW_ELEMENT,{acceptNode:function(n){
      if(n.nodeType===1)return aid.test(n.localName)?NodeFilter.FILTER_REJECT:NodeFilter.FILTER_SKIP;
      return NodeFilter.FILTER_ACCEPT;
    }});
    var picked='',after='';
    for(var n=w.nextNode();n&&after.length<40;n=w.nextNode()){
      var t=n.data;
      if(r.comparePoint(n,t.length)<0)continue;
      if(r.comparePoint(n,0)>0){
        if(!home.contains(n))break;
        after+=t;
        continue;
      }
      var from=n===r.startContainer?r.startOffset:0,to=n===r.endContainer?r.endOffset:t.length;
      picked+=t.slice(from,to);
      after+=t.slice(to);
    }
    function plain(t){return t.replace(/[\n\r\t\u00ad]+/g,'');}
    return [plain(picked),plain(after)];
    })();
""".trimIndent()

internal const val EPUB_SPEECH_QUIET = "window.__fumiha&&window.__fumiha.quiet();"

/** Highlight the full sentence while following the character currently being spoken. */
internal fun epubSpeakScript(selector: String?, sentence: String, hint: Int, offset: Int, flows: Boolean): String =
    EPUB_PAGE_SCRIPT + "\nwindow.__fumiha.speak(${selector?.let(JSONObject::quote) ?: "null"},${JSONObject.quote(sentence)},$hint,$offset,$flows);"

/** How far into the element at [selector] the page in view begins, in letters. */
internal fun epubFirstSeenScript(selector: String?): String =
    EPUB_PAGE_SCRIPT + "\nwindow.__fumiha.firstSeen(${selector?.let(JSONObject::quote) ?: "null"});"

/** Where one turn of the page brings the book: the file, how far through it, and which screen of it, from zero. */
internal data class EpubTurnTarget(val file: String, val share: Double, val screen: Int)

/**
 * The place one turn [forward] or back brings, from the [screen]th of the [screens] the chapter
 * [file] is laid out in, in a book whose chapters are [files] in reading order. Inside a chapter
 * it is the screen beside; past its end, the head of the next; before its head, the last screen of
 * the one before, which is known only once that chapter has been laid out ([screensOf]). Null where
 * it cannot be told for certain, and at either end of the book.
 */
internal fun epubTurnTarget(
    files: List<String>, file: String, screen: Int, screens: Int, forward: Boolean, screensOf: (String) -> Int?,
): EpubTurnTarget? {
    if (screens <= 0 || screen !in 0 until screens) return null
    val next = if (forward) screen + 1 else screen - 1
    if (next in 0 until screens) return EpubTurnTarget(file, next.toDouble() / screens, next)
    val at = files.indexOf(file).takeIf { it >= 0 } ?: return null
    val other = files.getOrNull(at + if (forward) 1 else -1) ?: return null
    if (forward) return EpubTurnTarget(other, 0.0, 0)
    val count = screensOf(other)?.takeIf { it > 0 } ?: return null
    return EpubTurnTarget(other, (count - 1).toDouble() / count, count - 1)
}

/** What a script answered, as the text the page wrote: the view hands it over as a JSON string. */
internal fun epubScriptText(answer: String?): String? =
    runCatching { org.json.JSONTokener(answer ?: return null).nextValue() as? String }.getOrNull()
