package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.TurkishHyphens

import android.os.SystemClock
import kotlinx.coroutines.delay
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layoutOf
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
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
 *
 * The same script carries out [EpubAutoAlignment]: on automatic alignment it measures the page and
 * adds the class `fh-justify` to the root element when justified text would look good, and again
 * whenever the EPUB engine changes the page's settings or the page is resized.
 */
internal fun epubHyphenationScript(bookLanguage: String?): String = EPUB_HYPHENATION_SCRIPT
    .replace("/*BOOK*/", jsQuote(bookLanguage.orEmpty()))
    .replace("/*VOWELS*/", jsString(TurkishHyphens.VOWELS))
    .replace("/*MIN_WORD*/", TurkishHyphens.MIN_WORD.toString())
    .replace("/*MIN_SIDE*/", TurkishHyphens.MIN_SIDE.toString())
    .replace("/*URL*/", jsQuote(TurkishHyphens.URL_LIKE.pattern))
    .replace("/*MIN_CHARS*/", EpubAutoAlignment.MIN_CHARS_PER_LINE.toString())

/** [text] as a double-quoted JavaScript string, safe to put inside a script element too. */
private fun jsQuote(text: String) = buildString {
    append('"')
    for (c in text) when {
        c == '"' || c == '\\' -> append('\\').append(c)
        c == '\n' -> append("\\n")
        c == '\r' -> append("\\r")
        c == '<' || c == '>' || c == '&' || c.code < 32 || c.code > 126 -> append("\\u%04x".format(c.code))
        else -> append(c)
    }
    append('"')
}

private fun jsString(text: String) = text.map {
    if (it.code < 128) it.toString() else "\\u%04x".format(it.code)
}.joinToString("", "'", "'")

private const val EPUB_HYPHENATION_SCRIPT = """(function () {
  if (window.fumihaHyphens) return;
  window.fumihaHyphens = true;
  var book = /*BOOK*/;
  var root = document.documentElement;
  if (book && !root.getAttribute('lang') && !root.getAttribute('xml:lang')) root.setAttribute('lang', book);
  var TURKISH = /^tr(?:[-_]|${'$'})/i;
  var SKIP = 'pre,code,kbd,samp,var,script,style,svg,math,textarea,title';
  function turkish(el) {
    for (; el && el.nodeType === 1; el = el.parentNode) {
      var l = el.getAttribute('lang') || el.getAttribute('xml:lang');
      if (l) return TURKISH.test(l);
    }
    return TURKISH.test(book);
  }
  function hyphenate() {
    if (!TURKISH.test(book) && !document.querySelector('[lang^="tr" i],[xml\\:lang^="tr" i]')) return;
    var VOWELS = /*VOWELS*/, MIN_WORD = /*MIN_WORD*/, MIN_SIDE = /*MIN_SIDE*/;
    var LATIN = /^\p{Script=Latin}+${'$'}/u, WORD = /[\p{L}\p{Nd}\p{Mn}]+/gu, URL_LIKE = new RegExp(/*URL*/, 'u');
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
      ':root[style*="readium-advanced-on"][style*="bodyHyphens:auto"] .fh-h::after{content:"\\00AD"}' +
      '.fh-hang{position:absolute;left:0;top:0;margin:0;padding:0;border:0;text-indent:0;line-height:normal;white-space:pre;pointer-events:none}' +
      '.fh-hang::before{content:"-"}';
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
  var MIN_CHARS = /*MIN_CHARS*/, dictionary = false;
  function blocks() {
    var list = document.body.querySelectorAll('p,li,blockquote,dd,div'), out = [];
    for (var i = 0; i < list.length && i < 400 && out.length < 12; i++) {
      var el = list[i], text = (el.textContent || '').replace(/\s+/g, ' ').trim();
      if (text.length < 80 || el.closest(SKIP) || el.querySelector('p,li,div,ul,ol,table,blockquote,section,pre')) continue;
      var cs = getComputedStyle(el), width = el.clientWidth - parseFloat(cs.paddingLeft) - parseFloat(cs.paddingRight);
      if (!(width > 0) || (cs.textAlign !== 'start' && cs.textAlign !== 'left' && cs.textAlign !== 'justify')) continue;
      out.push({ el: el, cs: cs, text: text, width: width });
    }
    return out;
  }
  function charsPerLine(list) {
    // Measured on a canvas: an element put into the page to be measured has the page laid out again.
    var pen = document.createElement('canvas').getContext('2d'), found = [];
    if (!pen) return 0;
    list.forEach(function (b) {
      var sample = b.text.slice(0, 160);
      if (b.cs.textTransform === 'uppercase') sample = sample.toUpperCase();
      pen.font = b.cs.fontStyle + ' ' + b.cs.fontWeight + ' ' + b.cs.fontSize + ' ' + b.cs.fontFamily;
      var w = pen.measureText(sample).width + (parseFloat(b.cs.letterSpacing) || 0) * sample.length;
      if (w > 0) found.push(b.width / (w / sample.length));
    });
    found.sort(function (a, b) { return a - b; });
    return found.length ? found[found.length >> 1] : 0;
  }
  function breaksNatively(list) {
    if (dictionary) return true;
    var lang = root.getAttribute('lang') || root.getAttribute('xml:lang') || book;
    if (!lang) return false;
    var seen = {}, words = [];
    list.forEach(function (b) {
      (b.text.match(/\p{L}{9,16}/gu) || []).forEach(function (w) {
        w = w.toLowerCase();
        if (!seen[w] && words.length < 10) { seen[w] = 1; words.push(w); }
      });
    });
    if (!words.length) return false;
    var probe = document.createElement('div'), s = probe.style;
    probe.setAttribute('lang', lang);
    s.cssText = 'position:absolute;visibility:hidden;left:0;top:0;width:3em;margin:0;padding:0;border:0;' +
      'font-size:16px;line-height:1.2;overflow-wrap:normal;word-break:normal;text-align:left';
    s.fontFamily = getComputedStyle(document.body).fontFamily;
    probe.textContent = words.join(' ');
    root.appendChild(probe);
    s.hyphens = s.webkitHyphens = 'manual';
    var plain = probe.offsetHeight;
    s.hyphens = s.webkitHyphens = 'auto';
    dictionary = probe.offsetHeight > plain;
    root.removeChild(probe);
    return dictionary;
  }
  function align() {
    var inline = root.getAttribute('style') || '';
    if (!document.body || !/readium-advanced-on/.test(inline) || !/--USER__textAlign:\s*start/.test(inline) ||
        getComputedStyle(root).writingMode !== 'horizontal-tb' || getComputedStyle(root).direction !== 'ltr') {
      root.classList.remove('fh-justify');
      return;
    }
    var hyphenating = /--USER__bodyHyphens:\s*auto/.test(inline);
    // Turkish breaks at every syllable, so it is justified without measuring; measuring lays the page out.
    if (hyphenating && turkish(root)) {
      root.classList.add('fh-justify');
      return;
    }
    var list = blocks();
    if (!list.length) return;
    var breakable = hyphenating && breaksNatively(list);
    root.classList.toggle('fh-justify', breakable || charsPerLine(list) >= MIN_CHARS);
  }
  // Where a line is so full that its hyphen does not fit, the web view breaks the word all the same
  // and leaves the hyphen out. There it is drawn hanging past the line's end, which moves nothing:
  // the lines, the pages and what is written over them stay as they are.
  var pass = 0;
  function hang() {
    var mine = ++pass, marks = document.querySelectorAll('.fh-h'), at = 0, columns = new Map();
    if (!marks.length) return;
    var shown = /--USER__bodyHyphens:\s*auto/.test(root.getAttribute('style') || '') && getComputedStyle(root).writingMode === 'horizontal-tb';
    function edges(el) {
      while (el.parentElement && getComputedStyle(el).display === 'inline') el = el.parentElement;
      var known = columns.get(el);
      if (!known) {
        var pad = parseFloat(getComputedStyle(el).paddingRight) || 0;
        known = Array.prototype.map.call(el.getClientRects(), function (r) { return [r.left, r.right - pad]; });
        columns.set(el, known);
      }
      return known;
    }
    // Where the letter before [mark] ends, when its line ends there with no hyphen.
    function end(mark) {
      var before = mark.previousSibling, after = mark.nextSibling;
      if (!before || !after || before.nodeType !== 3 || after.nodeType !== 3 || !before.length || !after.length || mark.offsetWidth > 0) return null;
      var range = document.createRange();
      range.setStart(before, before.length - 1); range.setEnd(before, before.length);
      var last = range.getClientRects(), box = last[last.length - 1];
      if (!box || !edges(mark.parentElement).some(function (e) { return box.right > e[1] - 24 && box.right <= e[1] + 2; })) return null;
      range.setStart(after, 0); range.setEnd(after, 1);
      var first = range.getClientRects(), next = first[first.length - 1];
      return next && Math.abs(next.left - box.right) > 24 ? box : null;
    }
    // A long chapter has tens of thousands of these: they are looked at a few at a time, and the page
    // is touched once, at the end, so that looking never has it laid out again.
    var found = [];
    function step() {
      if (mine !== pass) return;
      for (var stop = Math.min(at + 600, marks.length); at < stop; at++) {
        var box = end(marks[at]);
        if (box) found.push([marks[at], box, document.createElement('i')]);
      }
      if (at < marks.length) { setTimeout(step, 16); return; }
      // They stand at the end of the page, outside every paragraph: put into its word, a hyphen had
      // the paragraph broken anew, and the line after it took a hyphen of its own. Each is set in
      // its word's own type, with the sign every typeface has; the other came from another face and sat low.
      found.forEach(function (f) {
        var type = getComputedStyle(f[0].parentElement);
        f[2].className = 'fh-hang';
        f[2].style.font = type.font;
        f[2].style.color = type.color;
        document.body.appendChild(f[2]);
      });
      found.map(function (f) { return f[2].getClientRects()[0]; }).forEach(function (r, i) {
        var box = found[i][1];
        if (r) found[i][2].style.transform = 'translate(' + (box.right - r.left) + 'px,' + (box.top - r.top) + 'px)';
      });
    }
    document.querySelectorAll('.fh-hang').forEach(function (old) { old.remove(); });
    if (shown) step();
  }
  function watch() {
    var style = document.createElement('style');
    style.textContent = 'body p,body li,body blockquote{text-wrap:pretty;hyphenate-limit-chars:6 3 2}' +
      ':root.fh-justify{text-justify:inter-word}' +
      ':root.fh-justify[style*="readium-advanced-on"][style*="--USER__textAlign"]{text-align:justify}';
    document.head.appendChild(style);
    var timer = 0;
    function later() { clearTimeout(timer); timer = setTimeout(function () { align(); setTimeout(hang, 120); }, 30); }
    new MutationObserver(later).observe(root, { attributes: true, attributeFilter: ['style'] });
    window.addEventListener('resize', later);
    window.addEventListener('load', later);
    if (document.fonts && document.fonts.ready) document.fonts.ready.then(later);
    align();
    later();
  }
  function run() {
    if (!document.body) return;
    hyphenate();
    watch();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', run); else run();
})();"""

private val HEAD_END = Regex("</head\\s*>", RegexOption.IGNORE_CASE)

/** [page] with [script] put in at the end of its head, or as it was when it has none to put it in. */
internal fun withScriptInHead(page: ByteArray, script: String): ByteArray {
    val text = String(page, Charsets.ISO_8859_1)
    // A page that already carries it is left as it is: the book's pages can pass here more than once.
    if (script in text) return page
    val at = HEAD_END.find(text)?.range?.first ?: return page
    val tag = "<script type=\"text/javascript\">//<![CDATA[\n$script\n//]]></script>".toByteArray(Charsets.UTF_8)
    return page.copyOfRange(0, at) + tag + page.copyOfRange(at, page.size)
}

/**
 * A page of the book with [script] added. It is as long as the page was, so that the count of the
 * book's reading positions, worked out from the lengths of its pages, stays what it always was.
 */
private class ScriptedPage(
    private val source: Resource,
    private val script: String,
    private val url: Url,
    private val gate: PageGate,
) : TransformingResource(source) {
    override suspend fun transform(data: Try<ByteArray, ReadError>): Try<ByteArray, ReadError> {
        val since = SystemClock.elapsedRealtime()
        while (true) {
            val hold = gate.hold(url, since, SystemClock.elapsedRealtime())
            if (hold <= 0) break
            delay(hold)
        }
        return data.map { withScriptInHead(it, script) }
    }

    override suspend fun length() = source.length()
}

/**
 * Has the book's pages carry [epubHyphenationScript] once they are served, the page the reader is
 * going to ahead of the ones beside it ([gate]).
 */
internal fun Publication.Builder.hyphenatePages(gate: PageGate) {
    val language = manifest.metadata.languages.firstOrNull()
    val pages = manifest.readingOrder
        .filter { it.mediaType?.isHtml == true && manifest.metadata.presentation.layoutOf(it) != EpubLayout.FIXED }
        .mapTo(hashSetOf()) { it.url() }
    if (pages.isEmpty()) return
    val script = epubHyphenationScript(language)
    container = TransformingContainer(container) { url, resource ->
            if (url in pages) ScriptedPage(resource, script, url, gate) else resource
    }
}
