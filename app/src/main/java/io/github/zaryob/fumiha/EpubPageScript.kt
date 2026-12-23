package io.github.zaryob.fumiha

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

/** The pieces of text under an element that are read: furigana and what is not read aloud are left out. */
private val EPUB_TEXT_JS = """
  function texts(root){
    var silent=/(?:^|\s)(?:doc-)?(?:$EPUB_SILENT_ROLES)(?=\s|$)/i;
    var aid=/^(?:$EPUB_SILENT_TAGS)$/i;
    return document.createTreeWalker(root,NodeFilter.SHOW_TEXT|NodeFilter.SHOW_ELEMENT,{
      acceptNode:function(n){
        if(n.nodeType===Node.TEXT_NODE)return NodeFilter.FILTER_ACCEPT;
        if(aid.test(n.localName))return NodeFilter.FILTER_REJECT;
        return silent.test(n.getAttribute('epub:type')||'')||silent.test(n.getAttribute('role')||'')
          ?NodeFilter.FILTER_REJECT:NodeFilter.FILTER_SKIP;
      }
    });
  }
""".trim()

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
 * nothing in it.
 *
 * To name a letter by its number the chapter's text is counted, the same way as for reading aloud,
 * a piece of text at a time: a few milliseconds of it, then the page has its turn again. It is
 * kept until the page says its text has changed. The question a page turn waits for never counts:
 * a page that has not counted yet answers with its screen and says so, and is asked again.
 *
 * Only pages of horizontal lines read left to right answer; any other page says it has no place
 * for a note, and its handwriting stays on the layout it was written in.
 */
private val EPUB_INK_SCRIPT = """
if(!window.__fumihaInk){(function(){
  var I=window.__fumihaInk={},kept=null,part=null,due=false;
  $EPUB_TEXT_JS
  // Counts for so many milliseconds at most; true once the whole chapter is counted.
  function count(ms){
    if(kept)return true;
    if(!document.body)return false;
    if(!part)part={walk:texts(document.body),nodes:[],starts:[],lead:[],index:new Map(),texts:[],length:0,space:true};
    var end=performance.now()+ms,node,n=0;
    while((node=part.walk.nextNode())){
      var t=node.data.replace(/\u00AD/g,'').replace(/\s+/g,' ');
      if(part.space&&t.charAt(0)===' ')t=t.slice(1);
      if(t){
        part.index.set(node,part.nodes.length);
        part.nodes.push(node);part.starts.push(part.length);part.lead.push(part.space);part.texts.push(t);
        part.length+=t.length;part.space=t.charAt(t.length-1)===' ';
      }
      if(++n%16===0&&performance.now()>end)return false;
    }
    kept={text:part.texts.join(''),nodes:part.nodes,starts:part.starts,lead:part.lead,index:part.index,at:-1,offsets:null};
    part=null;
    return true;
  }
  function later(){
    if(due||kept)return;
    due=true;
    setTimeout(function(){due=false;if(!count(6))later();},0);
  }
  // Marks and underlines the reader lays over a page hold no text and leave the count as it is.
  function hasText(list){
    for(var i=0;i<list.length;i++)if(list[i].nodeType===3?list[i].data:list[i].nodeType===1&&list[i].textContent)return true;
    return false;
  }
  new MutationObserver(function(all){
    for(var i=0;i<all.length;i++)if(all[i].type==='characterData'||hasText(all[i].addedNodes)||hasText(all[i].removedNodes)){
      kept=null;part=null;later();
      return;
    }
  }).observe(document.documentElement,{childList:true,characterData:true,subtree:true});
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
  // Where in the k-th piece of text each of its counted letters is.
  function offsets(k){
    if(kept.at===k)return kept.offsets;
    var data=kept.nodes[k].data,space=kept.lead[k],out=[];
    for(var i=0;i<data.length;i++){
      var c=data.charAt(i);
      if(c==='\u00AD')continue;
      if(/\s/.test(c)){if(space)continue;space=true;}else space=false;
      out.push(i);
    }
    kept.at=k;kept.offsets=out;
    return out;
  }
  function pieceOf(i){
    var lo=0,hi=kept.starts.length-1;
    while(lo<hi){var mid=(lo+hi+1)>>1;if(kept.starts[mid]<=i)lo=mid;else hi=mid-1;}
    return lo;
  }
  function half(i,from,to){var c=kept.text.charCodeAt(i);return c>=from&&c<=to;}
  // A letter that takes two places is drawn once, at the first of them.
  function rectOf(i){
    if(i<0||i>=kept.text.length||half(i,0xDC00,0xDFFF))return null;
    var k=pieceOf(i),node=kept.nodes[k],o=offsets(k)[i-kept.starts[k]],range=document.createRange();
    if(o===undefined)return null;
    range.setStart(node,o);range.setEnd(node,Math.min(node.data.length,o+(half(i,0xD800,0xDBFF)?2:1)));
    var rects=range.getClientRects();
    for(var j=0;j<rects.length;j++)if(rects[j].width>0&&rects[j].height>0)return rects[j];
    return null;
  }
  function nodeAt(i){return kept.nodes[pieceOf(i)];}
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
  // The number of the letter at a point of the view, or -1 when no line is by it.
  function hit(x,y){
    var w=window.innerWidth;
    if(x<0||y<0||x>=w||y>=window.innerHeight)return -1;
    var range=document.caretRangeFromPoint(x,y),node=range&&range.startContainer;
    if(!node||node.nodeType!==3)return -1;
    var k=kept.index.get(node);
    if(k===undefined)return -1;
    var at=offsets(k),j=0;
    while(j+1<at.length&&at[j+1]<=range.startOffset)j++;
    var i=kept.starts[k]+j,box=rectOf(i)||rectOf(i-1);
    if(!box||box.right<0||box.left>=w)return -1;
    // The nearest text can lie far from the point; only a line the note stands by counts.
    return box.bottom<y-box.height*1.5||box.top>y+box.height*1.5?-1:i;
  }
  // The whole line the i-th letter stands on, from its first letter to its last.
  function lineOf(i){
    while(i>0&&!rectOf(i))i--;
    var home=rectOf(i);
    if(!home)return null;
    function walk(step){
      var last=i,near=home;
      for(var j=i+step,n=0;j>=0&&j<kept.text.length&&n<300;j+=step,n++){
        var q=rectOf(j);
        if(!q)continue;
        var off=Math.abs(q.top+q.height/2-near.top-near.height/2);
        if(off>Math.max(near.height,q.height)*0.6||(step<0?q.left>near.left+1:q.left<near.left-1))break;
        last=j;near=q;
      }
      return last;
    }
    var from=walk(-1),to=walk(1);
    while(from<to&&kept.text.charAt(from)===' ')from++;
    while(to>from&&kept.text.charAt(to)===' ')to--;
    return [from,to];
  }
  function near(l,t,r,b){
    var w=window.innerWidth,h=window.innerHeight,found=[],k;
    var L=l*w,T=t*h,R=r*w,B=b*h,C=(L+R)/2,size=fontOf(document.body.firstChild||document.body)||16;
    var y=T+Math.min((B-T)/2,size*1.2);
    function look(x,y){
      if(found.length>=6)return;
      var i=hit(x,y);
      if(i<0||found.some(function(f){return i>=f[0]&&i<=f[1];}))return;
      var line=lineOf(i);
      if(line&&!found.some(function(f){return line[0]===f[0];}))found.push(line);
    }
    var ys=[y,y-size*0.8,y+size*0.8,y-size*1.6,y+size*1.6],xs=[L+1,C,R-1];
    ys.forEach(function(v){xs.forEach(function(u){look(u,v);});});
    // No text under the note itself: the nearest beside it, then above and below.
    if(!found.length){
      for(k=1;k<=25;k++){xs.push(C+k*0.04*w);xs.push(C-k*0.04*w);}
      for(k=3;k<=8;k++){ys.push(y+k*12);ys.push(y-k*12);}
      for(k=0;k<ys.length&&!found.length;k++)for(var x=0;x<xs.length&&!found.length;x++)look(xs[x],ys[k]);
    }
    if(!found.length)return 'none';
    function n(v){return Math.round(v*100)/100;}
    var out=['ok',shown(),w,h];
    found.forEach(function(f){
      var letters=[],home=null,where=0,font=0,last=null;
      for(var i=f[0];i<=f[1];i++){
        var q=kept.text.charAt(i)===' '?null:rectOf(i);
        if(!q){letters.push('-');continue;}
        var node=nodeAt(i);
        if(node!==last){last=node;font=fontOf(node);}
        if(!home){home=q;where=i;}
        letters.push([n(q.left),n(q.top),n(q.width),n(q.height),n(font)].join(','));
      }
      var col=home?column(nodeAt(where),home):[0,0];
      out.push([f[0],n(col[0]),n(col[1])].join(','),letters.join(';'),kept.text.slice(f[0],f[1]+1+$EPUB_INK_SNIPPET));
    });
    return out.join('\n');
  }
  // The lines of text near each box, [left, top, right, bottom] in shares of the view.
  I.lines=function(boxes){
    if(!plain()||!window.innerWidth||!window.innerHeight||!document.caretRangeFromPoint||!count(Infinity))
      return boxes.map(function(){return 'none';}).join('\f');
    return boxes.map(function(b){return near(b[0],b[1],b[2],b[3]);}).join('\f');
  };
  // Where each of the anchors in list, [count, letters], is now, on whichever screen of the chapter.
  I.places=function(list){
    var w=window.innerWidth,h=window.innerHeight,at=shown(),fits=plain();
    var loaded=document.readyState==='complete'&&(!document.fonts||document.fonts.status!=='loading');
    if(fits&&!kept)later();
    if(at<0||!loaded||(fits&&!kept))return [at,w,h,'wait'].join('\n');
    var out=[at,w,h,'ready'];
    for(var k=0;k<list.length;k++){
      var line='-';
      if(fits){
        var i=list[k][0],t=list[k][1];
        if(!kept.text.startsWith(t,i)){
          var a=kept.text.lastIndexOf(t,i),b=kept.text.indexOf(t,i);
          i=a<0?b:b<0||i-a<=b-i?a:b;
        }
        var r=i>=0?rectOf(i):null;
        if(r){
          var ox=Math.floor((r.left+r.width/2)/w),oy=Math.floor((r.top+r.height/2)/h);
          var node=nodeAt(i),col=column(node,r);
          line=[at+ox+oy,r.left-ox*w,r.top-oy*h,r.width,r.height,fontOf(node),col[0]-ox*w,col[1]-ox*w].join(',');
        }
      }
      out.push(line);
    }
    return out.join('\n');
  };
})();}
""".trim()

/** Asks the page which lines of text the notes with these [boxes] stand by; [parseEpubInkLines] reads the answer. */
internal fun epubInkLinesScript(boxes: List<InkNoteBox>): String =
    "(function(){$EPUB_INK_SCRIPT\nreturn window.__fumihaInk.lines([" + boxes.joinToString(",") {
        "[${it.left / READER_INK_WIDTH},${it.top / READER_INK_HEIGHT},${it.right / READER_INK_WIDTH},${it.bottom / READER_INK_HEIGHT}]"
    } + "]);})()"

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
