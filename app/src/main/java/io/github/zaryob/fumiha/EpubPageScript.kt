package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.EPUB_INK_SNIPPET
import io.github.zaryob.fumiha.state.EpubInkAnchor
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
  function letters(selector){
    var root=null;
    try{root=selector?document.querySelector(selector):document.body;}catch(e){}
    if(!root)return null;
    var text='',nodes=[],offsets=[],space=true;
    var silent=/(?:^|\s)(?:doc-)?(?:$EPUB_SILENT_ROLES)(?=\s|$)/i;
    var aid=/^(?:$EPUB_SILENT_TAGS)$/i;
    var walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT|NodeFilter.SHOW_ELEMENT,{
      acceptNode:function(n){
        if(n.nodeType===Node.TEXT_NODE)return NodeFilter.FILTER_ACCEPT;
        if(aid.test(n.localName))return NodeFilter.FILTER_REJECT;
        return silent.test(n.getAttribute('epub:type')||'')||silent.test(n.getAttribute('role')||'')
          ?NodeFilter.FILTER_REJECT:NodeFilter.FILTER_SKIP;
      }
    }),node;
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

internal val EPUB_PAGE_SCRIPT = """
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
  F.quiet=function(){if(window.CSS&&CSS.highlights)CSS.highlights.delete('fumiha-speech');};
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
  F.speak=function(selector,sentence,hint,offset){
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
    if(window.CSS&&CSS.highlights&&window.Highlight){
      if(!document.getElementById('fumiha-speech-style')){
        var style=document.createElement('style');style.id='fumiha-speech-style';
        style.textContent='::highlight(fumiha-speech){text-decoration:underline 3px;text-underline-offset:0.22em;}';
        document.head.appendChild(style);
      }
      CSS.highlights.set('fumiha-speech',new Highlight(range));
    }
    function rect(i){
      var point=document.createRange();
      point.setStart(nodes[i],offsets[i]);point.setEnd(nodes[i],offsets[i]+1);
      return point.getClientRects()[0];
    }
    var here=Math.min(last,best+offset),r=rect(here);
    if(!r)return 'missing';
    if(!onPage(r)){
      if(window.__fumihaPages)return window.__fumihaPages.side(r)>0?'forward':'backward';
      var rtl=getComputedStyle(document.documentElement).direction==='rtl';
      var ahead=r.top>=window.innerHeight-1||(rtl?r.left< -1:r.left>=window.innerWidth-1);
      return ahead?'forward':'backward';
    }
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
internal fun epubSpeakScript(selector: String?, sentence: String, hint: Int, offset: Int): String =
    EPUB_PAGE_SCRIPT + "\nwindow.__fumiha.speak(${selector?.let(JSONObject::quote) ?: "null"},${JSONObject.quote(sentence)},$hint,$offset);"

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

/**
 * What the reader asks a page about the handwriting on it: which text a note was written by, and
 * where the text of notes written on other layouts is now. It is set up once in a page and changes
 * nothing in it. A chapter's letters are counted once and kept until its text changes, so asking
 * again costs a look-up for each note and no pass over the chapter.
 *
 * Only pages of horizontal lines read left to right answer; any other page says it has no place
 * for a note, and its handwriting stays on the layout it was written in.
 */
private val EPUB_INK_SCRIPT = """
if(!window.__fumihaInk){(function(){
  var I=window.__fumihaInk={},kept=null;
  $EPUB_LETTERS_JS
  function chapter(){
    var size=document.body?document.body.textContent.length:-1;
    if(!kept||kept.size!==size){
      var all=letters(null);
      if(!all)return null;
      var first=new Map();
      for(var i=0;i<all.nodes.length;i++)if(!first.has(all.nodes[i]))first.set(all.nodes[i],i);
      kept={size:size,all:all,first:first};
    }
    return kept;
  }
  function plain(){
    if(window.__fumihaPages||!document.body)return false;
    var b=getComputedStyle(document.body),d=getComputedStyle(document.documentElement);
    var mode=b.writingMode||b.webkitWritingMode||'horizontal-tb';
    return (mode==='horizontal-tb'||mode==='lr-tb'||mode==='lr')&&b.direction!=='rtl'&&d.direction!=='rtl';
  }
  function shown(){
    var d=document.scrollingElement||document.documentElement,w=window.innerWidth,h=window.innerHeight;
    if(!d||!w||!h)return -1;
    return Math.round(Math.abs(d.scrollLeft)/w)+Math.round(Math.abs(d.scrollTop)/h);
  }
  function rectOf(all,i){
    var range=document.createRange();
    range.setStart(all.nodes[i],all.offsets[i]);range.setEnd(all.nodes[i],all.offsets[i]+1);
    var rects=range.getClientRects();
    for(var k=0;k<rects.length;k++)if(rects[k].width>0&&rects[k].height>0)return rects[k];
    return null;
  }
  function fontOf(node){return parseFloat(getComputedStyle(node.parentElement).fontSize)||0;}
  // The column a letter stands in: the part of its paragraph that holds it.
  function column(node,r){
    var e=node.parentElement;
    while(e&&e!==document.body&&/^(?:inline|ruby|contents)/.test(getComputedStyle(e).display))e=e.parentElement;
    var boxes=(e||document.body).getClientRects();
    for(var k=0;k<boxes.length;k++){
      var b=boxes[k];
      if(r.top>=b.top-1&&r.bottom<=b.bottom+1&&r.left>=b.left-1&&r.right<=b.right+1)return [b.left,b.right];
    }
    return [r.left,r.right];
  }
  // The head of the line nearest the box l,t,r,b, given as shares of the view.
  I.anchor=function(l,t,r,b){
    var ch=plain()?chapter():null,w=window.innerWidth,h=window.innerHeight;
    if(!ch||!w||!h||!document.caretRangeFromPoint)return 'none';
    var all=ch.all;
    function hit(x,y){
      if(x<0||y<0||x>=w||y>=h)return -1;
      var range=document.caretRangeFromPoint(x,y),node=range&&range.startContainer;
      if(!node||node.nodeType!==3)return -1;
      var i=ch.first.get(node);
      if(i===undefined)return -1;
      while(i+1<all.nodes.length&&all.nodes[i+1]===node&&all.offsets[i+1]<=range.startOffset)i++;
      var box=rectOf(all,i);
      if(!box||box.right<0||box.left>=w)return -1;
      // The nearest text can lie far from the point; only a line the note stands by counts.
      return box.bottom<y-box.height*1.5||box.top>y+box.height*1.5?-1:i;
    }
    var cx=(l+r)/2*w,cy=(t+b)/2*h,xs=[cx,l*w,r*w],ys=[cy],k;
    for(k=1;k<=25;k++){xs.push(cx+k*0.04*w);xs.push(cx-k*0.04*w);}
    for(k=1;k<=8;k++){ys.push(cy+k*12);ys.push(cy-k*12);}
    var found=-1;
    for(var yi=0;yi<ys.length&&found<0;yi++)for(var xi=0;xi<xs.length&&found<0;xi++)found=hit(xs[xi],ys[yi]);
    if(found<0)return 'none';
    var line=rectOf(all,found),start=found;
    for(var i=found-1,n=0;i>=0&&n<400;i--,n++){
      if(all.text.charAt(i)===' ')continue;
      var q=rectOf(all,i);
      if(!q)continue;
      if(Math.abs(q.top-line.top)>line.height*0.6||q.left>line.left+1)break;
      start=i;line=q;
    }
    var col=column(all.nodes[start],line);
    return ['ok',shown(),w,h,start,line.left,line.top,line.width,line.height,fontOf(all.nodes[start]),col[0],col[1],
      all.text.substr(start,$EPUB_INK_SNIPPET)].join('\n');
  };
  // Where each of the anchors in list, [count, letters], is now, on whichever screen of the chapter.
  I.places=function(list){
    var w=window.innerWidth,h=window.innerHeight,at=shown(),out=[at,w,h];
    var ch=at>=0&&plain()?chapter():null;
    for(var k=0;k<list.length;k++){
      var line='-';
      if(ch){
        var all=ch.all,i=list[k][0],t=list[k][1];
        if(all.text.substr(i,t.length)!==t){
          var best=-1,hit=all.text.indexOf(t);
          while(hit>=0){if(best<0||Math.abs(hit-i)<Math.abs(best-i))best=hit;hit=all.text.indexOf(t,hit+1);}
          i=best;
        }
        var r=i>=0?rectOf(all,i):null;
        if(r){
          var ox=Math.floor((r.left+r.width/2)/w),oy=Math.floor((r.top+r.height/2)/h);
          var col=column(all.nodes[i],r);
          line=[at+ox+oy,r.left-ox*w,r.top-oy*h,r.width,r.height,fontOf(all.nodes[i]),col[0]-ox*w,col[1]-ox*w].join(',');
        }
      }
      out.push(line);
    }
    return out.join('\n');
  };
})();}
""".trim()

/** Asks the page which text the box [left], [top], [right], [bottom] stands by, given as shares of the view. */
internal fun epubInkAnchorScript(left: Float, top: Float, right: Float, bottom: Float): String =
    "(function(){$EPUB_INK_SCRIPT\nreturn window.__fumihaInk.anchor($left,$top,$right,$bottom);})()"

/**
 * Asks the page which screen it shows, as [EPUB_SCREEN_SCRIPT] does, and in the same answer where
 * [anchors] are now: one question for a page turn, whether or not the chapter has carried notes.
 */
internal fun epubInkPlacesScript(anchors: List<EpubInkAnchor>): String =
    "(function(){$EPUB_INK_SCRIPT\nreturn window.__fumihaInk.places([" +
        anchors.joinToString(",") { "[${it.index},${JSONObject.quote(it.snippet)}]" } + "]);})()"

/** What a script answered, as the text the page wrote: the view hands it over as a JSON string. */
internal fun epubScriptText(answer: String?): String? =
    runCatching { org.json.JSONTokener(answer ?: return null).nextValue() as? String }.getOrNull()
