package io.github.zaryob.fumiha

import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layoutOf
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.TransformingContainer
import org.readium.r2.shared.util.resource.TransformingResource

/**
 * What a book's pages are given so that their text can be broken at the end of a justified line.
 *
 * Android's web view hyphenates only in languages it has a dictionary for, and only when the page
 * says what language it is in. Many books say it in their package file alone, so the page is given
 * its language. Turkish has no dictionary at all, so there each syllable break is marked with an
 * empty element whose `::after` holds a soft hyphen: the line breaks there and shows a hyphen,
 * while the words themselves stay as they are, so marks, searches, copied text and the reader's
 * own word walks see exactly the book's text. Putting soft hyphens into the text itself would make
 * every saved highlight stop matching the page the moment hyphenation was turned on.
 *
 * The rules are [TurkishHyphens]'; this script repeats them in JavaScript and must be kept in step.
 */
internal fun epubHyphenationScript(bookLanguage: String?): String = EPUB_HYPHENATION_SCRIPT
    .replace("/*BOOK*/", org.json.JSONObject.quote(bookLanguage.orEmpty()))
    .replace("/*VOWELS*/", jsString(TurkishHyphens.VOWELS))
    .replace("/*MIN_WORD*/", TurkishHyphens.MIN_WORD.toString())
    .replace("/*MIN_SIDE*/", TurkishHyphens.MIN_SIDE.toString())
    .replace("/*URL*/", org.json.JSONObject.quote(TurkishHyphens.URL_LIKE.pattern))

private fun jsString(text: String) = text.map {
    if (it.code < 128) it.toString() else "\\u%04x".format(it.code)
}.joinToString("", "'", "'")

private const val EPUB_HYPHENATION_SCRIPT = """(function () {
  var book = /*BOOK*/;
  var root = document.documentElement;
  if (book && !root.getAttribute('lang') && !root.getAttribute('xml:lang')) root.setAttribute('lang', book);
  var TURKISH = /^tr(?:[-_]|${'$'})/i;
  function run() {
    if (!document.body) return;
    if (!TURKISH.test(book) && !document.querySelector('[lang^="tr" i],[xml\\:lang^="tr" i]')) return;
    var VOWELS = /*VOWELS*/, MIN_WORD = /*MIN_WORD*/, MIN_SIDE = /*MIN_SIDE*/;
    var LATIN = /^\p{Script=Latin}+${'$'}/u, WORD = /[\p{L}\p{Nd}\p{Mn}]+/gu, URL_LIKE = new RegExp(/*URL*/, 'u');
    var SKIP = 'pre,code,kbd,samp,var,script,style,svg,math,textarea,title';
    function turkish(el) {
      for (; el && el.nodeType === 1; el = el.parentNode) {
        var l = el.getAttribute('lang') || el.getAttribute('xml:lang');
        if (l) return TURKISH.test(l);
      }
      return TURKISH.test(book);
    }
    function breaks(w) {
      if (w.length < MIN_WORD || !LATIN.test(w)) return [];
      var v = [], out = [], i;
      for (i = 0; i < w.length; i++) if (VOWELS.indexOf(w.charAt(i)) >= 0) v.push(i);
      for (i = 0; i + 1 < v.length; i++) {
        var gap = v[i + 1] - v[i] - 1;
        var at = gap === 0 ? v[i + 1] : gap === 1 ? v[i] + 1 : gap === 2 ? v[i] + 2 : v[i + 1] - 1;
        if (at >= MIN_SIDE && w.length - at >= MIN_SIDE) out.push(at);
      }
      return out;
    }
    function cuts(data) {
      var out = [], m, token = /\S+/g;
      while ((m = token.exec(data))) {
        var t = m[0];
        if (t.length < MIN_WORD || t.indexOf('\u00ad') >= 0 || URL_LIKE.test(t)) continue;
        WORD.lastIndex = 0;
        var w;
        while ((w = WORD.exec(t))) {
          var b = breaks(w[0]);
          for (var i = 0; i < b.length; i++) out.push(m.index + w.index + b[i]);
        }
      }
      return out;
    }
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), nodes = [], node;
    while ((node = walker.nextNode())) {
      var parent = node.parentNode;
      if (!parent || parent.nodeType !== 1 || node.data.length < MIN_WORD || !/\p{L}/u.test(node.data)) continue;
      if (parent.closest(SKIP) || !turkish(parent)) continue;
      nodes.push(node);
    }
    if (!nodes.length) return;
    var style = document.createElement('style');
    style.textContent = '.fh-h{display:inline;margin:0;padding:0;border:0}' +
      ':root[style*="readium-advanced-on"][style*="bodyHyphens: auto"] .fh-h::after,' +
      ':root[style*="readium-advanced-on"][style*="bodyHyphens:auto"] .fh-h::after{content:"\\00AD"}';
    document.head.appendChild(style);
    nodes.forEach(function (n) {
      var at = cuts(n.data);
      if (!at.length) return;
      var frag = document.createDocumentFragment(), from = 0;
      at.forEach(function (i) {
        frag.appendChild(document.createTextNode(n.data.slice(from, i)));
        var mark = document.createElement('span');
        mark.className = 'fh-h';
        frag.appendChild(mark);
        from = i;
      });
      frag.appendChild(document.createTextNode(n.data.slice(from)));
      n.parentNode.replaceChild(frag, n);
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', run); else run();
})();"""

private val HEAD_END = Regex("</head\\s*>", RegexOption.IGNORE_CASE)

/** [page] with [script] put in at the end of its head, or as it was when it has none to put it in. */
internal fun withScriptInHead(page: ByteArray, script: String): ByteArray {
    val text = String(page, Charsets.ISO_8859_1)
    val at = HEAD_END.find(text)?.range?.first ?: return page
    val tag = "<script type=\"text/javascript\">//<![CDATA[\n$script\n//]]></script>".toByteArray(Charsets.UTF_8)
    return page.copyOfRange(0, at) + tag + page.copyOfRange(at, page.size)
}

/**
 * A page of the book with [script] added. It is as long as the page was, so that the count of the
 * book's reading positions, worked out from the lengths of its pages, stays what it always was.
 */
private class ScriptedPage(private val source: Resource, private val script: String) : TransformingResource(source) {
    override suspend fun transform(data: Try<ByteArray, ReadError>): Try<ByteArray, ReadError> =
        data.map { withScriptInHead(it, script) }

    override suspend fun length() = source.length()
}

/** Has the book's pages carry [epubHyphenationScript] once they are served. */
internal fun Publication.Builder.hyphenatePages() {
    val language = manifest.metadata.languages.firstOrNull()
    val pages = manifest.readingOrder
        .filter { it.mediaType?.isHtml == true && manifest.metadata.presentation.layoutOf(it) != EpubLayout.FIXED }
        .mapTo(hashSetOf()) { it.url() }
    if (pages.isEmpty()) return
    val script = epubHyphenationScript(language)
    container = TransformingContainer(container) { url, resource ->
            if (url in pages) ScriptedPage(resource, script) else resource
    }
}
