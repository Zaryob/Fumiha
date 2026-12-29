package io.github.zaryob.fumiha.state

/** How long a new mark takes over its words, however many lines they fill. */
const val MARK_SWEEP_MS = 450

/** How long the line under the sentence read aloud takes to pass to the next one. */
const val LINE_FLOW_MS = 300

/** The name a mark's boxes carry in a book's page on Android, so that the script finds them. */
const val EPUB_MARK_NAME = "data-fumiha-mark"

/**
 * How a new mark is drawn over its words in a book's own page, for both apps. The page asks for it
 * only where things may move; everywhere else a mark is simply put there. No text is touched or laid
 * out again: `grow` lengthens the range of a highlight letter by letter, and `boxes` uncovers the
 * boxes Android lays over the lines, one after another. `line` keeps the line under the sentence
 * read aloud and has it flow from one sentence to the next.
 */
const val EPUB_SWEEP_JS = """
(function(){
  if(window.__fumihaSweep)return;
  var S=window.__fumihaSweep={},running=[];
  // The app's standard curve: cubic-bezier(.2,0,0,1).
  function eased(t){
    if(t<=0)return 0;
    if(t>=1)return 1;
    var lo=0,hi=1,u=t;
    for(var i=0;i<18;i++){
      u=(lo+hi)/2;
      if(.6*(1-u)*(1-u)*u+u*u*u<t)lo=u;else hi=u;
    }
    return 3*(1-u)*u*u+u*u*u;
  }
  function begin(end){running.push(end);}
  function over(end){var at=running.indexOf(end);if(at>=0)running.splice(at,1);}
  // Leads draw from 0 to 1 in ms. What comes back ends it at once.
  function run(ms,draw){
    var start=0,done=false,frame=0;
    function end(){
      if(done)return;
      done=true;cancelAnimationFrame(frame);over(end);draw(1);
    }
    function step(now){
      if(done)return;
      if(!start)start=now;
      var at=(now-start)/ms;
      if(at>=1)return end();
      draw(at);
      frame=requestAnimationFrame(step);
    }
    begin(end);draw(0);frame=requestAnimationFrame(step);
    return end;
  }
  // Every mark on its way is whole at once: a finger is on the page, or a picture of it is taken.
  S.finish=function(){running.slice().forEach(function(end){end();});};
  window.addEventListener('touchstart',S.finish,{capture:true,passive:true});

  // The letters of a range, piece by piece of the page's text.
  function letters(range){
    var parts=[],count=0,from=range.startContainer,to=range.endContainer;
    var root=range.commonAncestorContainer;
    if(root.nodeType===3)root=root.parentNode;
    var walker=document.createTreeWalker(root,NodeFilter.SHOW_TEXT),node=from;
    if(from.nodeType===3)walker.currentNode=from;else node=walker.nextNode();
    for(;node;node=walker.nextNode()){
      var a=node===from?range.startOffset:0,b=node===to?range.endOffset:node.length;
      if(b>a&&/\S/.test(node.data.slice(a,b))){parts.push({node:node,from:a,at:count,length:b-a});count+=b-a;}
      if(node===to)break;
    }
    return {parts:parts,count:count};
  }
  function place(all,at){
    for(var i=0;i<all.parts.length;i++){
      var part=all.parts[i];
      if(at>part.at+part.length)continue;
      var offset=part.from+at-part.at,next=part.node.data.charCodeAt(offset);
      // Never between the two halves of one sign.
      if(next>=0xDC00&&next<=0xDFFF)offset++;
      return [part.node,offset];
    }
    return null;
  }
  // The part of a range between two shares of its letters, or null for none.
  function piece(all,from,to){
    var a=Math.round(all.count*from),b=Math.round(all.count*to);
    if(b<=a)return null;
    var start=place(all,a),end=place(all,b);
    if(!start||!end)return null;
    var range=document.createRange();
    range.setStart(start[0],start[1]);range.setEnd(end[0],end[1]);
    return range;
  }
  // Adds a range to a highlight from its first letter to its last.
  S.grow=function(highlight,range,ms){
    var all=letters(range),shown=null;
    run(ms,function(at){
      var next=at>=1?range:piece(all,0,eased(at));
      if(shown)highlight.delete(shown);
      if(next)highlight.add(next);
      shown=next;
    });
  };

  function shown(name,ranges){
    if(!ranges.length){CSS.highlights.delete(name);return;}
    var highlight=new Highlight();
    ranges.forEach(function(range){highlight.add(range);});
    CSS.highlights.set(name,highlight);
  }
  function inView(range){
    return Array.prototype.some.call(range.getClientRects(),function(r){
      return r.right>1&&r.left<window.innerWidth-1&&r.bottom>0&&r.top<window.innerHeight-1;
    });
  }
  var LINE='fumiha-speech',spoken=null,passing=null;
  // Safari's engine leaves a bit of the line under the last letter when it goes: an outline nobody
  // sees, a pixel wider each other time, has the whole page painted again. Nothing is laid out anew.
  var leavesBits=/AppleWebKit/.test(navigator.userAgent)&&!/Chrome|Android/.test(navigator.userAgent),wide=false;
  function wipe(){
    if(!leavesBits||!document.body)return;
    wide=!wide;
    document.body.style.outline=(wide?2:1)+'px solid transparent';
  }
  // Which parts of the line under the sentence before and of the one under this sentence are there.
  S.flow=function(at,both,ahead){
    var gone=both?eased(at/.7):1,come=both?eased((at-.3)/.7):eased(at);
    return ahead?{old:[gone,1],now:[0,come]}:{old:[0,1-gone],now:[1-come,1]};
  };
  // Puts the line under range: at once, or flowing there from the sentence before. After a page has
  // turned that sentence is out of view, and the line only comes.
  S.line=function(range,flows){
    var before=spoken,same=false,ahead=true;
    try{
      same=!!before&&before.compareBoundaryPoints(Range.START_TO_START,range)===0&&before.compareBoundaryPoints(Range.END_TO_END,range)===0;
      ahead=!before||before.compareBoundaryPoints(Range.START_TO_START,range)<=0;
    }catch(e){before=null;}
    // The same sentence, asked for again while it is read: what is on its way goes on.
    if(same&&passing)return;
    if(passing)passing();
    spoken=range;
    if(!flows||same){shown(LINE,[range]);wipe();return;}
    var old=before&&inView(before)?letters(before):null,now=letters(range),ended=false;
    var end=run($LINE_FLOW_MS,function(at){
      if(at>=1){ended=true;passing=null;if(spoken===range)shown(LINE,[range]);wipe();return;}
      var parts=S.flow(at,!!old,ahead);
      shown(LINE,[old&&piece(old,parts.old[0],parts.old[1]),piece(now,parts.now[0],parts.now[1])].filter(Boolean));
    });
    if(!ended)passing=end;
  };
  // Nothing is read any more.
  S.quiet=function(){
    spoken=null;
    if(passing)passing();
    shown(LINE,[]);
    wipe();
  };

  // How far each box is covered with the first share of them all drawn, in the order they are read.
  S.covers=function(boxes,share,look){
    var down=look.vertical,rtl=look.rtl,column=look.column||Infinity;
    function page(box){return column===Infinity?0:Math.floor((box.left+2)/column);}
    var order=boxes.map(function(box,i){return i;}).sort(function(i,j){
      var a=boxes[i],b=boxes[j];
      if(down){
        if(Math.abs(a.left+a.width/2-b.left-b.width/2)>Math.min(a.width,b.width)/2)return b.left-a.left;
        return a.top-b.top;
      }
      if(page(a)!==page(b))return rtl?page(b)-page(a):page(a)-page(b);
      if(Math.abs(a.top+a.height/2-b.top-b.height/2)>Math.min(a.height,b.height)/2)return a.top-b.top;
      return rtl?b.left-a.left:a.left-b.left;
    });
    function length(box){return down?box.height:box.width;}
    var left=share*boxes.reduce(function(sum,box){return sum+length(box);},0),covered=[];
    order.forEach(function(i){
      var whole=length(boxes[i]),drawn=Math.max(0,Math.min(whole,left));
      left-=whole;
      covered[i]=share>=1||whole<=0?0:1-drawn/whole;
    });
    return covered;
  };
  // Uncovers the boxes of the mark named id. It is asked for before the mark is laid on the page, so
  // that the mark is never seen whole first; the boxes may be laid anew while it runs.
  S.boxes=function(id,ms){
    var name='[$EPUB_MARK_NAME="'+id+'"]',share=0,stop=null,done=false;
    var rule=document.createElement('style');
    rule.textContent=name+'{clip-path:inset(0 100% 0 0)}';
    document.head.appendChild(rule);
    function draw(){
      var all=Array.prototype.slice.call(document.querySelectorAll(name));
      if(!all.length)return false;
      var root=getComputedStyle(document.documentElement),words=getComputedStyle(document.body);
      var mode=all[0].dataset.writingMode||words.writingMode||'';
      var columns=parseInt(root.columnCount,10)||1;
      var look={
        vertical:mode.indexOf('vertical')===0,
        // A Japanese book turns from the right, yet its rows are read from the left.
        rtl:words.direction==='rtl'&&!/^(?:ja|zh|ko)/i.test(document.documentElement.lang||document.body.lang||''),
        column:window.innerWidth/columns
      };
      var covered=S.covers(all.map(function(box){return box.getBoundingClientRect();}),share,look);
      all.forEach(function(box,i){
        var far=(covered[i]*100).toFixed(2)+'%';
        box.style.clipPath=!covered[i]?'none':look.vertical?'inset(0 -1em '+far+' -1em)':
          look.rtl?'inset(-1em 0 -1em '+far+')':'inset(-1em '+far+' -1em 0)';
      });
      return true;
    }
    function end(){
      if(done)return;
      done=true;observer.disconnect();clearTimeout(limit);over(end);rule.remove();
      Array.prototype.forEach.call(document.querySelectorAll(name),function(box){box.style.clipPath='';});
      if(stop)stop();
    }
    function laid(){
      if(done||!draw()||stop)return;
      stop=run(ms,function(at){
        if(at>=1)return end();
        share=eased(at);draw();
      });
    }
    var observer=new MutationObserver(laid);
    observer.observe(document.documentElement,{childList:true,subtree:true});
    // The words may not be found on the page at all.
    var limit=setTimeout(function(){if(!stop)end();},1500);
    begin(end);
  };
})();
"""

/** Has the mark named [id] drawn over its words as soon as it is laid on the page. */
fun epubMarkSweepScript(id: String): String = "$EPUB_SWEEP_JS\nwindow.__fumihaSweep.boxes('$id',$MARK_SWEEP_MS);"

/** Makes every mark still on its way whole. */
const val EPUB_SWEEP_FINISH = "window.__fumihaSweep&&window.__fumihaSweep.finish();"

/** [id] where it can stand in a page's markup as it is; a mark kept by another app may be named anyhow. */
fun epubMarkName(id: String): String? = id.takeIf { it.isNotEmpty() && it.all { c -> c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '_' } }
