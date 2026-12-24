package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.READER_INK_HEIGHT
import io.github.zaryob.fumiha.ink.READER_INK_WIDTH

/*
 * What the page of an EPUB runs to say which text a note stands by, and where that text is now. The
 * engine of every platform runs the same script, so a letter has the same number on all of them.
 */

// The page script skips the very same nodes when locating the sentence being spoken.
const val EPUB_SILENT_ROLES = "footnote|footnotes|endnote|endnotes|noteref|pagebreak|pageheader|pagefooter"
// Furigana says the word beside it a second time, in the letters it is read by.
const val EPUB_SILENT_TAGS = "rt|rp"

/** The pieces of text under an element that are read: furigana and what is not read aloud are left out. */
val EPUB_TEXT_JS = """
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
fun epubInkLinesScript(boxes: List<InkNoteBox>): String =
    "(function(){$EPUB_INK_SCRIPT\nreturn window.__fumihaInk.lines([" + boxes.joinToString(",") {
        "[${it.left / READER_INK_WIDTH},${it.top / READER_INK_HEIGHT},${it.right / READER_INK_WIDTH},${it.bottom / READER_INK_HEIGHT}]"
    } + "]);})()"

/**
 * Asks the page which screen it shows, as the screen script does, and in the same answer where
 * [anchors] are now: one question for a page turn, whether or not the chapter has carried notes.
 */
fun epubInkPlacesScript(anchors: List<EpubInkAnchor>): String =
    "(function(){$EPUB_INK_SCRIPT\nreturn window.__fumihaInk.places([" +
        anchors.joinToString(",") { "[${it.index},${jsQuoted(it.snippet)}]" } + "]);})()"

/** [text] as a string a script can hold. */
fun jsQuoted(text: String): String = buildString {
    append('"')
    for (c in text) when {
        c == '"' || c == '\\' -> append('\\').append(c)
        c < ' ' || c == '<' || c == '\u2028' || c == '\u2029' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
        else -> append(c)
    }
    append('"')
}
