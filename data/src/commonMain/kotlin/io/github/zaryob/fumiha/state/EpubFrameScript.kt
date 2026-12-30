package io.github.zaryob.fumiha.state

/**
 * Draws the frames of framed marks in a page whose other marks are the browser's own highlights,
 * which cannot have a border: the iPhone's books. The frames lie over the words in a layer outside
 * the body, so no text is touched, counted or laid out again. The page calls `clear` before it
 * measures itself and `place` once its lines stand where they will.
 */
const val EPUB_FRAME_JS = """
(function(){
  if(window.__fumihaFrames)return;
  var F=window.__fumihaFrames={},frames=[],dots=[],layer=null;
  // One box for each line of words: the pieces a line is made of are joined, those of the next are not.
  F.lines=function(rects,down){
    var lines=[];
    rects.forEach(function(r){
      if(!(r.right-r.left>.5&&r.bottom-r.top>.5))return;
      var box={left:r.left,top:r.top,right:r.right,bottom:r.bottom},last=lines[lines.length-1];
      if(last){
        var over=down?Math.min(last.right,box.right)-Math.max(last.left,box.left):Math.min(last.bottom,box.bottom)-Math.max(last.top,box.top);
        var thin=down?Math.min(last.right-last.left,box.right-box.left):Math.min(last.bottom-last.top,box.bottom-box.top);
        var gap=down?Math.max(last.top,box.top)-Math.min(last.bottom,box.bottom):Math.max(last.left,box.left)-Math.min(last.right,box.right);
        // Wider apart than a letter is tall is the same line of another column.
        var tall=down?last.right-last.left:last.bottom-last.top;
        if(over>thin/2&&gap<tall){
          last.left=Math.min(last.left,box.left);last.top=Math.min(last.top,box.top);
          last.right=Math.max(last.right,box.right);last.bottom=Math.max(last.bottom,box.bottom);
          return;
        }
      }
      lines.push(box);
    });
    return lines;
  };
  // The places of the words in a range, without the readings set over them.
  F.rects=function(range){
    var root=range.commonAncestorContainer,rects=[],node;
    var walker=document.createTreeWalker(root.nodeType===3?root.parentNode:root,NodeFilter.SHOW_TEXT);
    while((node=walker.nextNode())){
      if(!range.intersectsNode(node)||(node.parentElement&&node.parentElement.closest('rt,rp')))continue;
      var a=node===range.startContainer?range.startOffset:0,b=node===range.endContainer?range.endOffset:node.length;
      if(b<=a||!/\S/.test(node.data.slice(a,b)))continue;
      var part=document.createRange();
      part.setStart(node,a);part.setEnd(node,b);
      rects=rects.concat(Array.prototype.slice.call(part.getClientRects()));
    }
    return rects;
  };
  F.clear=function(){if(layer)layer.remove();layer=null;};
  F.place=function(){
    F.clear();
    if((!frames.length&&!dots.length)||!document.body)return;
    layer=document.createElement('div');
    layer.setAttribute('aria-hidden','true');
    layer.style.cssText='all:initial;position:absolute;left:0;top:0;width:0;height:0;pointer-events:none';
    document.documentElement.appendChild(layer);
    var from=layer.getBoundingClientRect(),down=getComputedStyle(document.body).writingMode.indexOf('vertical')===0;
    frames.forEach(function(frame){
      F.lines(F.rects(frame.range),down).forEach(function(r){
        var box=document.createElement('div');
        if(frame.id)box.setAttribute('$EPUB_MARK_NAME',frame.id);
        box.style.cssText='all:initial;position:absolute;box-sizing:border-box;pointer-events:none;border:2px solid '+frame.color+
          ';left:'+(r.left-from.left-2)+'px;top:'+(r.top-from.top)+'px;width:'+(r.right-r.left+4)+'px;height:'+(r.bottom-r.top)+'px';
        layer.appendChild(box);
      });
    });
    // A small dot beside the last words of a mark whose note is kept with them, in the page's own ink.
    var ink=getComputedStyle(document.body).color||'#000';
    dots.forEach(function(range){
      var lines=F.lines(F.rects(range),down),r=lines.length?lines[lines.length-1]:null;
      if(!r)return;
      var dot=document.createElement('div');
      dot.style.cssText='all:initial;position:absolute;box-sizing:border-box;pointer-events:none;width:5px;height:5px;border-radius:50%;background:'+ink+
        ';left:'+(r.right-from.left+4)+'px;top:'+(r.top-from.top-4)+'px';
      layer.appendChild(dot);
    });
  };
  // All the framed marks of the page ([{id, range, color}]) and the ranges whose notes a dot marks.
  F.set=function(next,marked){frames=next;dots=marked||[];F.place();};
})();
"""
