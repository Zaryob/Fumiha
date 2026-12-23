package io.github.zaryob.fumiha

/**
 * The first letter an EPUB page showed, [letter] letters into its chapter [file], when the book view
 * was [width] by [height]. A view of another size breaks the lines elsewhere, and the share of the
 * chapter that was the head of a page before can lie a page further on; the book is sent back to this
 * letter instead. It stays the same while only the size changes, so a page made narrow and wide
 * again comes back to where it was. [share] and [screen] say which page it was last shown on.
 */
internal data class EpubFirstLetter(
    val file: String,
    val letter: Int,
    val share: Double,
    val screen: Int,
    val width: Int,
    val height: Int,
) {
    fun shownAt(width: Int, height: Int): Boolean = this.width == width && this.height == height

    /** Whether the book is still on the page this letter was seen on. */
    fun stillAt(file: String?, share: Double?): Boolean =
        this.file == file && kotlin.math.abs(this.share - (share ?: 0.0)) < 1e-6
}

/** What a page says of a letter: the [screen] of the chapter it is on, of [screens], and the [letter] itself. */
internal data class EpubLetterPlace(val screen: Int, val screens: Int, val letter: Int) {
    val share: Double get() = screen.toDouble() / screens
}

internal fun epubLetterPlace(answer: String?): EpubLetterPlace? {
    val said = answer?.trim('"')?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
    if (said.size != 3 || said[1] <= 0 || said[0] !in 0 until said[1] || said[2] < 0) return null
    return EpubLetterPlace(said[0], said[1], said[2])
}

/** The chapter's words in order. A soft hyphen is not counted: it comes and goes with the look of the book. */
private const val LETTERS = """
  var d=document.scrollingElement||document.documentElement,w=window.innerWidth;
  if(!d||!w||!document.body)return '';
  var walker=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT),nodes=[],node;
  while((node=walker.nextNode()))if(/\S/.test(node.data))nodes.push(node);
  function plain(t){return t.replace(/\u00ad/g,'').length;}
  function rect(n,i){var r=document.createRange();r.setStart(n,i);r.setEnd(n,i+1);return r.getClientRects()[0];}
  function said(r,letter){
    return Math.floor((r.left+Math.abs(d.scrollLeft)+1)/w)+','+Math.max(1,Math.round(d.scrollWidth/w))+','+letter;
  }
"""

/** Asks the page in view for the first letter it shows. The lines run on from page to page, so it is found by halving. */
internal const val EPUB_FIRST_LETTER_SCRIPT = "(function(){" + LETTERS + """
  function end(i){var r=document.createRange();r.selectNodeContents(nodes[i]);r=r.getBoundingClientRect();return r.width>0?r.right:null;}
  var lo=0,hi=nodes.length,mid,at,e;
  while(lo<hi){
    mid=(lo+hi)>>1;at=mid;e=null;
    while(at<hi&&(e=end(at))===null)at++;
    if(e===null)hi=mid;else if(e<=1)lo=at+1;else hi=mid;
  }
  while(lo<nodes.length&&end(lo)===null)lo++;
  if(lo>=nodes.length)return '';
  var n=nodes[lo],from=0,to=n.data.length,r;
  while(from<to){
    mid=(from+to)>>1;at=mid;r=null;
    while(at<to&&!(r=rect(n,at)))at++;
    if(!r)to=mid;else if(r.right<=1)from=at+1;else to=mid;
  }
  while(from<n.data.length&&!(r=rect(n,from)))from++;
  if(from>=n.data.length)return '';
  var before=0;for(var i=0;i<lo;i++)before+=plain(nodes[i].data);
  return said(r,before+plain(n.data.slice(0,from)));
})()"""

/** Asks a page which screen of its chapter the letter [letter] is on now. */
internal fun epubLetterScript(letter: Int): String = "(function(){var letter=$letter;" + LETTERS + """
  var left=letter;
  for(var i=0;i<nodes.length;i++){
    var t=nodes[i].data,size=plain(t);
    if(left>=size){left-=size;continue;}
    for(var k=0;k<t.length;k++){
      if(t.charCodeAt(k)===173)continue;
      if(left>0){left--;continue;}
      var r=rect(nodes[i],k);
      if(r)return said(r,letter);
    }
    left=0;
  }
  return '';
})()"""
