package io.github.zaryob.fumiha

import android.webkit.WebView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/**
 * Pages for a book of vertical lines.
 *
 * The EPUB engine lays such a chapter out as one strip that scrolls sideways and has no pages for it: asked
 * for the next page it opened the next chapter, and a finger left the lines cut wherever it stopped.
 * The strip is kept, since the EPUB engine counts the place in the book by how far it is scrolled, and the
 * page cuts it into screens itself. A page runs from one whole line to another; whatever the screen
 * shows beyond them, a line cut by its edge, is covered. The lines are found where they are drawn,
 * each glyph with its ruby and emphasis marks, so a page never begins or ends inside one.
 *
 * Places are counted leftwards from the chapter's right edge, where it begins. The script also lifts
 * The EPUB engine's cap on the length of a line, which left the text a band across the middle of the screen,
 * and keeps the finger from scrolling the strip: a stroke across the page turns it instead. Two
 * digits that the book left lying on their side are stood next to each other across the line. It is
 * safe to run twice, and does nothing in a chapter that is still loading.
 */
internal const val VERTICAL_PAGES_SCRIPT = """(function () {
  var P = window.__fumihaPages;
  if (P) { P.settle(); return; }
  if (!document.body || document.readyState === 'loading') return;
  P = window.__fumihaPages = { start: 0, end: 0, offset: 0, last: false };
  var root = document.documentElement;
  var view = document.scrollingElement || root;
  var GAP = 2, STEP = 8, LEAST = 8;
  var anchor = null, seen = '';
  var bound = '', until = 0;
  var probe = document.createRange();

  // The screen is rarely a whole number of CSS pixels wide, and a mask that stops short shows a sliver.
  var pane = document.createElement('div');
  pane.setAttribute('aria-hidden', 'true');
  pane.style.cssText = 'position:absolute;top:0;right:0;width:100vw;height:100vh;visibility:hidden;pointer-events:none';
  root.appendChild(pane);
  function width() { return pane.getBoundingClientRect().width || root.clientWidth; }
  function height() { return pane.getBoundingClientRect().height || root.clientHeight; }
  function offset() { return -view.scrollLeft; }
  function margin() { return parseFloat(getComputedStyle(root).paddingRight) || 0; }
  function shape() { return width() + ' ' + height() + ' ' + Math.round(document.body.getBoundingClientRect().width); }

  // The page keeps the EPUB engine's place, a share of the chapter's width, while the lines grow taller.
  var share = view.scrollWidth > 0 ? offset() / view.scrollWidth : 0;
  var ended = offset() > 1 && offset() >= view.scrollWidth - width() - 1;
  var style = document.createElement('style');
  style.id = 'fumiha-vertical';
  style.textContent = 'html,body{writing-mode:vertical-rl!important;-webkit-writing-mode:vertical-rl!important}' +
    'html body{max-height:none!important;height:100vh!important}' +
    'html{touch-action:none!important;overscroll-behavior:none!important}' +
    '.fumiha-page-mask{position:absolute;top:0;height:100vh;width:0;z-index:2147483647}' +
    '#fumiha-page-room{position:absolute;top:0;width:1px;height:1px;visibility:hidden;pointer-events:none;display:none}' +
    '.fumiha-pair{text-combine-upright:all;-webkit-text-combine:horizontal}';
  document.head.appendChild(style);

  // Two digits, or two marks of surprise, stand side by side across a vertical line. A book that
  // leaves them lying on their side is set right before its lines are measured.
  (function () {
    var pair = /(^|[^0-9A-Za-z.,:\/%!?-])([0-9]{2}|[!?]{2})(?![0-9A-Za-z.,:\/%!?-])/;
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
    var found = [], node;
    while ((node = walker.nextNode())) if (pair.test(node.data)) found.push(node);
    found.forEach(function (text) {
      var parent = text.parentElement;
      if (!parent || parent.closest('rt,rp,pre,code,script,style,textarea,svg,math')) return;
      var styles = getComputedStyle(parent);
      if (styles.writingMode.indexOf('vertical') !== 0 || styles.textOrientation === 'upright') return;
      if ((styles.textCombineUpright || 'none') !== 'none') return;
      var rest = text, match;
      while ((match = pair.exec(rest.data))) {
        var two = rest.splitText(match.index + match[1].length);
        rest = two.splitText(2);
        var span = document.createElement('span');
        span.className = 'fumiha-pair';
        two.parentNode.insertBefore(span, two);
        span.appendChild(two);
      }
    });
  })();
  function piece(id, name) {
    var element = document.createElement('div');
    if (id) element.id = id;
    if (name) element.className = name;
    element.setAttribute('aria-hidden', 'true');
    root.appendChild(element);
    return element;
  }
  var before = piece('', 'fumiha-page-mask'), after = piece('', 'fumiha-page-mask'), room = piece('fumiha-page-room', '');

  // What is drawn across the upright line at x: a glyph with its ruby and emphasis marks, or a picture.
  function drawn(x, y, styles) {
    var hit = document.elementFromPoint(x, y);
    if (!hit) return null;
    var picture = hit.closest('img,svg,video,canvas,object,iframe');
    if (picture) {
      var box = picture.getBoundingClientRect();
      return box.left < x - 1 && box.right > x + 1 ? [box.left, box.right] : null;
    }
    var caret = document.caretRangeFromPoint(x, y);
    if (!caret || caret.startContainer.nodeType !== 3) return null;
    var node = caret.startContainer, parent = node.parentElement, found = null;
    if (!parent) return null;
    var known = styles.get(parent);
    if (!known) {
      var computed = getComputedStyle(parent);
      var emphasis = computed.webkitTextEmphasisStyle || computed.textEmphasisStyle || 'none';
      var marks = emphasis === 'none' ? 0 : /left/.test(computed.webkitTextEmphasisPosition || computed.textEmphasisPosition || '') ? -1 : 1;
      var joined = (computed.textCombineUpright || 'none') !== 'none' || (computed.webkitTextCombine || 'none') !== 'none';
      known = { size: parseFloat(computed.fontSize) || 16, marks: marks, ruby: parent.closest('ruby'), joined: joined };
      styles.set(parent, known);
    }
    for (var i = caret.startOffset - 1; i <= caret.startOffset; i++) {
      if (i < 0 || i >= node.length) continue;
      probe.setStart(node, i);
      probe.setEnd(node, i + 1);
      var rects = probe.getClientRects();
      for (var j = 0; j < rects.length; j++) {
        var middle = (rects[j].left + rects[j].right) / 2;
        if (rects[j].width <= 0) continue;
        // Letters set side by side across the line share one square.
        if (known.joined) { var square = parent.getBoundingClientRect(); middle = (square.left + square.right) / 2; }
        var left = middle - known.size / 2, right = middle + known.size / 2;
        if (known.marks < 0) left -= known.size * 0.6;
        if (known.marks > 0) right += known.size * 0.6;
        if (known.ruby) {
          var reach = parseFloat(getComputedStyle(known.ruby).fontSize) || known.size;
          var parts = [known.ruby].concat(Array.prototype.slice.call(known.ruby.getElementsByTagName('rt')));
          for (var k = 0; k < parts.length; k++) {
            var boxes = parts[k].getClientRects();
            for (var n = 0; n < boxes.length; n++) {
              if (boxes[n].width <= 0 || boxes[n].right < middle - 2 * reach || boxes[n].left > middle + 2 * reach) continue;
              left = Math.min(left, boxes[n].left);
              right = Math.max(right, boxes[n].right);
            }
          }
        }
        if (left < x - 1 && right > x + 1) found = found ? [Math.min(found[0], left), Math.max(found[1], right)] : [left, right];
      }
    }
    return found;
  }

  function straddler(x) {
    var found = null, styles = new Map(), tall = height();
    before.style.pointerEvents = after.style.pointerEvents = 'none';
    x = Math.min(Math.max(x, 0.5), width() - 0.5);
    for (var y = 2; y < tall; y += STEP) {
      var one = drawn(x, y, styles);
      if (one) found = found ? [Math.min(found[0], one[0]), Math.max(found[1], one[1])] : one;
    }
    return found;
  }

  function clear(color) { return color === 'transparent' || /rgba\(.*,\s*0\)/.test(color); }

  function paint() {
    var color = getComputedStyle(root).backgroundColor;
    if (clear(color)) color = getComputedStyle(document.body).backgroundColor;
    if (clear(color)) color = '#fff';
    before.style.background = after.style.background = color;
    before.style.right = P.offset + 'px';
    before.style.width = Math.max(0, P.start - P.offset) + 'px';
    after.style.right = P.end + 'px';
    after.style.width = Math.max(0, P.offset + width() - P.end) + 'px';
  }

  // Shows the page that starts at [start], counted leftwards from the chapter's right edge.
  function show(start, end) {
    var wide = width(), side = margin();
    room.style.display = 'none';
    var whole = view.scrollWidth;
    var at = Math.max(0, start - side);
    P.last = at + wide >= whole - 1;
    if (P.last) {
      at = Math.max(at, whole - wide, 0);
      if (at + wide > whole) {
        room.style.right = (at + wide - 1) + 'px';
        room.style.display = 'block';
      }
    }
    view.scrollLeft = -at;
    at = offset();
    var limit = at + wide - side;
    if (end == null) {
      end = limit;
      for (var turn = 0; turn < 3 && !P.last; turn++) {
        var line = straddler(wide - (end - at));
        var cut = line ? wide - line[1] + at - GAP : end;
        if (!line || cut - start < LEAST) break;
        end = cut;
      }
    }
    P.start = start;
    P.end = Math.min(end, limit);
    P.offset = at;
    paint();
    seen = shape();
    before.style.pointerEvents = after.style.pointerEvents = 'none';
    anchor = document.caretRangeFromPoint(Math.max(1, wide - (start - at) - GAP - 3), height() / 3);
    before.style.pointerEvents = after.style.pointerEvents = '';
  }

  // Makes a page of where the view was scrolled to, starting with the line found at its right margin.
  function land() {
    var wide = width(), side = margin();
    room.style.display = 'none';
    var whole = view.scrollWidth, at = offset();
    if (at <= 1) return show(side);
    var line = straddler(wide - side);
    if (!line) return show(at + side);
    if (at >= whole - wide - 1) return show(wide - line[0] + at);
    show(wide - line[1] + at - GAP);
  }

  // Shows the page whose first line holds the place [far] from the chapter's right edge.
  function open(far) {
    // A place on the chapter's first screen is on its first page, from the chapter's very start: sent
    // there by its middle, a chapter's heading was cut in half at the right edge.
    if (far <= width() - margin()) return show(margin());
    room.style.right = (far + width()) + 'px';
    room.style.display = 'block';
    view.scrollLeft = -Math.max(0, far - margin());
    land();
  }

  // The EPUB engine sends a chapter to its start or end as it is turned to, and then scrolls it natively by whole
  // screens, which leaves the start a part of a screen away; for a moment the chapter keeps to where it was sent.
  function rest() {
    if (bound === 'start') return show(margin());
    room.style.display = 'none';
    view.scrollLeft = -view.scrollWidth;
    land();
  }
  function strayed() { return Math.abs(offset() - P.offset) > 1.5; }
  function follow() {
    if (bound && Date.now() < until) rest();
    else land();
  }

  function relayout() {
    if (P.offset <= 0.5 && !strayed()) return show(margin());
    var box = anchor && anchor.startContainer.isConnected ? anchor.getBoundingClientRect() : null;
    if (box && (box.width > 0 || box.height > 0)) open(width() - (box.left + box.right) / 2 + offset());
    else land();
  }

  P.settle = function () {
    if (seen !== shape()) relayout();
    else if (strayed()) follow();
    else paint();
  };

  P.turn = function (direction) {
    P.settle();
    until = 0;
    var wide = width(), side = margin();
    if (direction > 0) {
      if (P.last) return 'edge';
      show(P.end);
      return 'moved';
    }
    if (P.offset <= 0.5) return 'edge';
    var end = P.start, at = end - (wide - side);
    if (at <= wide / 8) { show(side); return 'moved'; }
    view.scrollLeft = -Math.ceil(at);
    at = offset();
    var line = straddler(wide - side);
    var start = line ? wide - line[0] + at : at + side;
    if (end - start < LEAST) start = at + side;
    show(start, end);
    return 'moved';
  };

  // Where the page stands in its chapter, as a share of the chapter's width from its start, and the
  // words it opens with: The EPUB engine follows vertical lines only up and down, so it never sees a page turn.
  P.place = function () {
    var words = '', before = '';
    if (anchor && anchor.startContainer.nodeType === 3) {
      words = anchor.startContainer.data.substr(anchor.startOffset, 40);
      // What comes before the page tells it from an earlier page that opens with the same words.
      try {
        var lead = document.createRange();
        lead.setStart(document.body, 0);
        lead.setEnd(anchor.startContainer, anchor.startOffset);
        before = lead.toString().slice(-60);
      } catch (error) {}
    }
    var whole = Math.max(1, view.scrollWidth - width());
    return encodeURIComponent(JSON.stringify({ share: P.last ? 1 : Math.min(1, Math.max(0, (P.start - margin()) / whole)), words: words, before: before }));
  };

  // Where [box] lies: 0 on the page, 1 on a later page, -1 on an earlier one.
  P.side = function (box) {
    var middle = width() - (box.left + box.right) / 2 + offset();
    return middle < P.start ? -1 : middle > P.end ? 1 : 0;
  };

  // Shows the page holding the place of a the EPUB engine locator; The EPUB engine itself scrolls vertical text only up and down.
  P.reveal = function (locator) {
    var box = null;
    until = 0;
    var places = (locator && locator.locations) || {};
    if (window.readium && ((locator && locator.text && locator.text.highlight) || places.cssSelector)) {
      var measure = Range.prototype.getBoundingClientRect;
      Range.prototype.getBoundingClientRect = function () {
        var rects = this.getClientRects();
        box = rects.length ? rects[0] : measure.call(this);
        return measure.call(this);
      };
      try { window.readium.scrollToLocator(locator); } catch (error) {} finally { Range.prototype.getBoundingClientRect = measure; }
      if (box) { open(width() - (box.left + box.right) / 2 + offset()); return true; }
    }
    var ids = places.fragments || [];
    for (var i = 0; i < ids.length && !box; i++) {
      var element = document.getElementById(ids[i]);
      if (element) box = element.getClientRects()[0] || element.getBoundingClientRect();
    }
    if (!box) return false;
    open(width() - box.right + offset() + 1);
    return true;
  };

  window.addEventListener('scroll', function () { if (strayed()) follow(); }, { passive: true });
  window.addEventListener('resize', function () { P.settle(); });
  if (window.ResizeObserver) new ResizeObserver(function () { if (seen !== shape()) relayout(); }).observe(document.body);
  function wrap(name, around) {
    var plain = window.readium && window.readium[name];
    if (typeof plain === 'function') window.readium[name] = function () { return around(plain, this, arguments); };
  }
  wrap('setCSSProperties', function (plain, self, given) {
    var answer = plain.apply(self, given);
    P.settle();
    return answer;
  });
  ['scrollToStart', 'scrollToEnd'].forEach(function (name) {
    wrap(name, function (plain, self, given) {
      var answer = plain.apply(self, given);
      bound = name === 'scrollToStart' ? 'start' : 'end';
      until = Date.now() + 700;
      rest();
      return answer;
    });
  });
  ['scrollToPosition', 'scrollToId', 'scrollToLocator'].forEach(function (name) {
    wrap(name, function (plain, self, given) {
      until = 0;
      var answer = plain.apply(self, given);
      if (strayed()) land();
      return answer;
    });
  });

  var touch = null;
  document.addEventListener('touchstart', function (event) {
    touch = event.touches.length === 1 ? { x: event.touches[0].clientX, y: event.touches[0].clientY } : null;
  }, { passive: true, capture: true });
  document.addEventListener('touchend', function (event) {
    var from = touch, to = event.changedTouches[0];
    touch = null;
    if (!from || !to || event.touches.length) return;
    var across = to.clientX - from.x, along = to.clientY - from.y;
    if (Math.abs(across) < 40 || Math.abs(across) < 1.5 * Math.abs(along)) return;
    var selection = window.getSelection();
    if (selection && !selection.isCollapsed) return;
    P.turn(across > 0 ? 1 : -1);
  }, { passive: true, capture: true });

  view.scrollLeft = ended ? -view.scrollWidth : -share * view.scrollWidth;
  land();
})();"""

/**
 * Pages every chapter the navigator holds. The chapters beside the one in view are loaded ahead, and
 * are paged before they are turned to: only then does a chapter know that the EPUB engine sent it to its
 * start or its end.
 */
internal fun EpubNavigatorFragment.pageVerticalLines() = eachChapter("if (!window.__fumihaPages) $VERTICAL_PAGES_SCRIPT") { chapter ->
    chapter.evaluateJavascript(VERTICAL_PAGES_PRESENT) { present ->
        if (present != "1") chapter.evaluateJavascript(VERTICAL_PAGES_SCRIPT, null)
    }
}

/**
 * Lays every chapter the navigator holds in rows, whatever its own styles say: for a book written in
 * vertical lines that is read in rows.
 */
internal fun EpubNavigatorFragment.layHorizontalLines() = eachChapter(HORIZONTAL_LINES_SCRIPT) { chapter ->
    chapter.evaluateJavascript(HORIZONTAL_LINES_SCRIPT, null)
}

/**
 * Brings [target] back into view once its chapter lies in rows. The EPUB engine went there while the chapter
 * still had its own vertical styles, so by a measure that no longer holds.
 */
@OptIn(ExperimentalReadiumApi::class)
internal suspend fun EpubNavigatorFragment.settleHorizontalPlace(target: Locator) {
    repeat(VERTICAL_REVEAL_TRIES) {
        val laid = if (currentLocator.value.href == target.href) {
            runCatching { evaluateJavascript(HORIZONTAL_LINES_SCRIPT) }.getOrNull()
        } else {
            null
        }
        if (laid != null && laid != "0") {
            go(target, false)
            return
        }
        delay(VERTICAL_REVEAL_WAIT_MS)
    }
}

/** Shows the furigana of every chapter the navigator holds, or takes it off the page. */
internal fun EpubNavigatorFragment.showFurigana(shown: Boolean) {
    val script = if (shown) FURIGANA_SHOWN_SCRIPT else FURIGANA_HIDDEN_SCRIPT
    eachChapter(script) { chapter -> chapter.evaluateJavascript(script, null) }
}

/**
 * Does [act] in every chapter the navigator holds. Should their web views not be found, [inView] is
 * still run in the chapter in view, which the EPUB engine reaches itself; the chapters beside it
 * are then laid when they are turned to.
 */
@OptIn(ExperimentalReadiumApi::class)
private fun EpubNavigatorFragment.eachChapter(inView: String, act: (WebView) -> Unit) {
    val chapters = epubChapterViews(view ?: return, "to lay its lines")
    if (chapters.isNotEmpty()) return chapters.forEach(act)
    lifecycleScope.launch { runCatching { evaluateJavascript(inView) } }
}

/**
 * Turns a page of vertical lines. At the chapter's last page, or its first, the EPUB engine is asked for
 * the chapter beside it.
 */
@OptIn(ExperimentalReadiumApi::class)
internal suspend fun EpubNavigatorFragment.turnVerticalPage(forward: Boolean, moved: (Locator) -> Unit = {}): Boolean {
    if (askVerticalPages("turn(${if (forward) 1 else -1})") == "moved") {
        verticalPlace()?.let(moved)
        return true
    }
    return if (forward) goForward(false) else goBackward(false)
}

/**
 * The place of the page of vertical lines in view: The EPUB engine's own place in the chapter with the share
 * of the chapter the page stands at, and the words it opens with, by which it is found again.
 */
@OptIn(ExperimentalReadiumApi::class)
internal suspend fun EpubNavigatorFragment.verticalPlace(): Locator? {
    val raw = askVerticalPages("place()") ?: return null
    // Sent as a URI component, so that no quote or backslash of the words is lost on the way.
    val place = runCatching { org.json.JSONObject(java.net.URLDecoder.decode(raw, "UTF-8")) }.getOrNull() ?: return null
    val here = currentLocator.value
    val words = place.optString("words").trim()
    return here.copy(
        locations = here.locations.copy(progression = place.optDouble("share", 0.0).coerceIn(0.0, 1.0), position = null, totalProgression = null),
        text = if (words.isEmpty()) here.text else Locator.Text(before = place.optString("before").ifEmpty { null }, highlight = words),
    )
}

/**
 * Shows the page of vertical lines that holds [target], once its chapter is the one in view. The EPUB engine
 * brings a sentence or a heading into view by scrolling up and down only, which leaves a strip that
 * runs sideways where it was.
 */
@OptIn(ExperimentalReadiumApi::class)
internal suspend fun EpubNavigatorFragment.revealVerticalPlace(target: Locator) {
    val call = "reveal(${target.toJSON()})"
    repeat(VERTICAL_REVEAL_TRIES) {
        if (currentLocator.value.href == target.href && askVerticalPages(call) != null) return
        delay(VERTICAL_REVEAL_WAIT_MS)
    }
}

/** Asks the pages of the chapter in view, paging the chapter first when it is not paged yet. */
@OptIn(ExperimentalReadiumApi::class)
private suspend fun EpubNavigatorFragment.askVerticalPages(call: String): String? {
    val ask = "window.__fumihaPages ? String(window.__fumihaPages.$call) : '';"
    val answer = runCatching { evaluateJavascript(ask) }.getOrNull()?.trim('"')
    if (!answer.isNullOrEmpty()) return answer
    return runCatching { evaluateJavascript("$VERTICAL_PAGES_SCRIPT\n$ask") }.getOrNull()?.trim('"')?.ifEmpty { null }
}

private const val FURIGANA_HIDDEN_SCRIPT = """(function () {
  if (!document.head || document.getElementById('fumiha-furigana')) return;
  var style = document.createElement('style');
  style.id = 'fumiha-furigana';
  style.textContent = 'rt,rp{display:none!important}';
  document.head.appendChild(style);
  if (window.__fumihaPages) window.__fumihaPages.settle();
})();"""

private const val FURIGANA_SHOWN_SCRIPT = """(function () {
  var style = document.getElementById('fumiha-furigana');
  if (!style) return;
  style.remove();
  if (window.__fumihaPages) window.__fumihaPages.settle();
})();"""

/** Overrules a chapter's vertical styles once, and does nothing in a chapter that is still loading. */
private const val HORIZONTAL_LINES_SCRIPT = """(function () {
  if (!document.body || document.readyState === 'loading') return 0;
  if (document.getElementById('fumiha-horizontal')) return 1;
  var view = document.scrollingElement || document.documentElement;
  var share = view.scrollWidth > 0 ? Math.abs(view.scrollLeft) / view.scrollWidth : 0;
  var style = document.createElement('style');
  style.id = 'fumiha-horizontal';
  style.textContent = 'html,body{writing-mode:horizontal-tb!important;-webkit-writing-mode:horizontal-tb!important}';
  (document.head || document.documentElement).appendChild(style);
  if (window.readium && share > 0 && share < 1) window.readium.scrollToPosition(share);
  return 2;
})();"""

private const val VERTICAL_PAGES_PRESENT = "window.__fumihaPages ? 1 : 0"
private const val VERTICAL_REVEAL_TRIES = 20
private const val VERTICAL_REVEAL_WAIT_MS = 120L
