package io.github.zaryob.fumiha.state

/**
 * Answers the letters the reader picked and the ones that follow them in the same block, both without
 * furigana. Japanese is written without spaces, so a word's ending often lies just past the pick.
 */
val EPUB_PICKED_SCRIPT = """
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
