# Changelog

Notable changes to Fumiha, newest first. Each section is a git tag (`git tag -l 'v*'`)
and lists what changed since the tag before it; the date is the tag's. What is on `main`
after the last tag stands under Unreleased.

## v1.4.9 — 2027-01-01

- PDF pages now follow your finger live while curling—including in width-fitted and cropped layouts—without changing the reading position until release, while vertical drags scroll continuously during the gesture.
- Fixed the faint horizontal grey hairline at the bottom of odd-height cropped PDF pages on 3× iPhone displays and kept cropped pages centered above the phone quick bar.
- Opening another page of the same book side-by-side now keeps the two positions independent by default ("Turn together" remains opt-in), and "Two pages in landscape" is now a separate Appearance setting.
- Phone pen shortcuts stay bound to their saved slots with refined tool sheets and stroke width preview; reader Back/Forward trail buttons are styled as clear pills and the foot-line return offer clears after 5 seconds.
- Book closing cover animation now mirrors the opening curve, and phone menu/contents sheets follow the finger when pulled down.
- Added missing English and Japanese translations for shelf removal and mark labels.

## v1.4.8 — 2027-01-01

- Split-pane resizing follows the finger live while dragging the divider, with a single binding line drawn at the divider's position.
- The reader's paper ground now applies across the whole app (library, notebooks, and menus) and defaults to following the device's light/dark appearance.
- On phones, the bottom bar stays above the keyboard, menu and contents sheets can be pulled down by their header to dismiss, and top safe-area padding applies only to full-height sheets.
- Improved small touch targets, e-ink grey contrast, note quote attachment, and cleared the return-to-note trail when leaving the opened page.

## v1.4.7 — 2026-12-30

- Phones have dedicated views for notes, quotes, bookmarks, search and dictionaries.
- Saved notes can be read before editing and sent to a notebook with their handwriting. Tablet users can choose what to do with a lasso selection.
- The reader shows the chapter under the page and highlights the sentence being read aloud on colour screens.
- Fixed-layout pages follow the sepia reading theme. Page layout accounts for screen insets and the space beside a notebook.
- On iPad, books can open in separate windows. On iPhone, the quick bar, tabs and navigation back to notes have been updated.
- E-ink screens use greys for black-and-white content, and the front light stays on while the reader sleeps.

## v1.4.6 — 2026-12-29

- In a flowing book shown in two columns on Android, the bookmark ribbon hangs on the page the bookmark belongs to. The bookmark button takes off the bookmarks of both pages, as on an iPad.
- Where a chapter's last column stands alone in the middle, the ribbon hangs at the screen's corner, clear of the words.
- The selection, dictionary, translation and note cards, the read-aloud bar and "go to page" go down as they close.
- A finished book is no longer offered under "Continue", also while it is still among the open books.
- On an iPhone or iPad the app could close as a book was left, when the system read the screen for a tool such as VoiceOver at that moment.
- On an e-ink tablet the pen's panels and the text box have the square, ruled buttons of the rest of the app.
- A book can stand on more than one shelf. "Add to shelf" shows every shelf with a tick, and shelves taken away or renamed follow to your other devices.
- On a phone a note's handwriting has the whole page to write on. Notes written before keep their shape, and version 1.4.5 shows a long note smaller.
- On a phone the note page can also put the marked words into your notebook as the note is kept, and shows the handwriting while you type.
- Words sent to a notebook on a phone find their own place on the page, as on a tablet.
- A bookmark's row on a phone shows the first words of its page.
- Quotes that stand in a notebook can be chosen, deleted and exported from the book's list of notes on a phone, and put back.
- The text encoding is chosen for one book at a time.
- On a folding phone that lies open, a book's cover turns on the fold.
- On an iPhone and iPad an inflected Japanese word is found in the dictionary by its plain form, as on Android.
- While a dictionary is added on an iPhone or iPad, the message says how far it is.
- On an iPhone a note says the right page also while the keyboard is up, and the waves behind "Opening…" reach the camera's side of the screen.
- On an iPad a book opened from the Files app opens in the library's window, also when a notebook has a window of its own. A notebook whose window was closed can be opened in the library's window again.

## v1.4.5 — 2026-12-29

Phones
- A loop drawn with the lasso stays on the page with four choices: to the notebook, copy, delete and leave. One Undo takes back a copy or a deletion.
- With one word chosen, its meaning from an offline dictionary stands at the head of the menu.
- A notebook's text box has smaller and larger letters while it is typed.
- The settings have the typeface, the names whose reading was corrected, and a way to remove every book from the library. The files, notes and reading places stay.
- The questions about downloading a voice and about disconnecting sync rise from the foot of the page.

iPhone and iPad
- A book that cannot be opened says so on a page of its own, with "Open with" and the way back.
- The sentence being read aloud is underlined instead of having a yellow ground.
- A flowing book's screen can be held upright or on its side, and the book's file is among the things to share.
- A PDF with small type offers once to crop its margins on an iPhone.
- The cover of a PDF or a comic opens once its first page is there.
- A book left on its first pages is among the books to go on with.
- An iPad's page grid has a heading, column buttons and a box for the page number.

Tablets and e-ink
- "To notebook" puts a quote in its place by itself; it stays picked, to be moved. On colour tablets its card flies there from the sentence.

Everywhere
- The eraser's line is light on dark paper.
- A touch ends a cover's opening or closing, the shelf's movement and the other effects at once.
- The selection, dictionary, translation and note cards come up from the foot of a phone's page.

## v1.4.4 — 2026-12-29

Phones
- The pen bar has Redo beside Undo, and the pen in hand stands a little higher among the saved pens.
- The page's text box opens as a sheet over the keyboard, with the sizes and "Add".
- A paper of one's own that is deleted can be put back for ten seconds.
- A picked box or quote on a notebook's page can be copied with "Duplicate".
- A PDF's contents have a "Pages" tab with the pages as small pictures and a box for a page number.
- "Select text" and "Marks drawn with the pen" are in the More list of a PDF; "Crop and split" is laid out as rows that say what they do, with one row that clears the crop and the regions.
- The menu always shows the time and the battery; the switch in the settings is for the foot line only.
- The quick bar can stay on the page while reading, at the foot or at the side.
- On an Android phone a flowing book's screen can be held upright or on its side.

Tablets
- Back shuts an open pen panel first and lays the pen down on the next press.

## v1.4.3 — 2026-12-29

Tablets
- The tap zones page shows the four layouts as large cards under the map, with a line saying what to do until a zone is chosen.
- The sync settings open with their explanation set across the row.
- A search of the settings that finds nothing says so with a picture and what to try.
- The profile colour is chosen from five swatches with their names, and the colours are deeper.
- Statistics with nothing read yet show a picture, a heading and a line instead of an empty chart.

## v1.4.2 — 2026-12-29

Tablets
- The band at the top of the library shows the other open books as small covers beside the book being read; a touch opens one.
- A folder and a shelf are shown by the covers of the first books in them.
- In "Select" each cover has a round mark at its lower corner, filled once the book is chosen.
- An empty shelf list, empty favourites and a filter that leaves nothing say so with a picture, a heading and a line, and a button where there is something to do.
- A search that finds nothing says which words it looked for and where else to look.
- "All authors" lists the authors as rows.
- Each action on a book's card has its own icon.

## v1.4.1 — 2026-12-29

Tablets
- A book and a notebook have the same pen bar, in the same order; only Select, Text and Shape change places in a notebook. Lying down, its buttons are 48 dp high.
- The pen's panels are raised over the page by a shadow, and what is chosen in them stands on the book's pale colour.
- The band between a book and the notebook beside it carries the pattern of the notebook's cover.

## v1.4.0 — 2026-12-29

Tablets
- The foot line of a book starts with "Menu", which opens the reader's menu; the notebook beside a book has the same line.
- With a night page the menus, panels and the book map are dark too.
- Each open book's tab carries a stripe in that book's own colour.
- A setting that is on or off has one round switch.
- The notes list shows every filter at once, in two rows: the kinds of mark, then the chapter and the colours with their own squares.
- A search inside a book says the chapter and the position beside each result.
- The translation beside a book says what it waits for with a picture, a heading and the buttons that help: choosing another language, downloading the language pack, trying again.

## v1.3.10 — 2026-12-29

- The tour's sample book stays in the library when the tour is over, in the app's language, with the highlight made in the tour, a note and a quote in the notebook. A phone that has only the sample book shows it with "Open the sample" and the way to add a book of one's own. It can be removed like any book, and only the tour brings it back. It is left out of syncs and backups and does not count in reading time.
- The tour's first card moves on by itself once the page has been turned.
- The question about syncing waits for a book of the reader's own.

## v1.3.9 — 2026-12-29

Reading
- A book is finished when its last page is turned forward, or when it is left for the library from its last page. The first time, its cover closes under a "Finished" stamp with the day and how long the reading took.
- On a phone, "← Library" and "N open books" stand in a row of their own at the top of the reader's menu, and the library shows the open books beside the last notebook. The list of open books closes a book with the word "Close". E-ink phones keep the earlier menu.
- After "Done" on a phone's pen bar the foot line ends in a "Pen" button that brings the bar back, in a book the pen was used in. With the bar folded a finger turns the page; a stylus still writes.
- On a phone a book and its notebook have a tab each at the foot; "Stacked" is still a choice, and the default on e-ink.
- "To notebook" puts a quote into the notebook without leaving the page, and says where with "Change" and "Open".
- A fifth kind of mark, a frame round the chosen words.
- After three days away from a book the foot line says "You were here", with a way to the chapter's start, until the first page turn.
- A bookmark's ribbon is smaller where a phone's margins are narrow, so it does not cover the last word of the first line.
- What was written in white shows dark on a light page. The stroke itself is kept white.

Library and notebooks
- After a notebook is deleted a bar offers "Undo" for 10 seconds. The notebook is among the deleted ones either way.
- One of the reader's own highlights is shown each day on the notebooks screen of a phone; it can be switched off in Settings.
- On Android several books can be chosen at once in the file picker; the question about a book from a nearby device names the sender; holding the app's icon offers Continue, Last notebook and Listen.
- The question about syncing comes once the library has its first book.
- On Android a chosen word can be handed to another app from the dictionary sheet.
- The translation sheet says when a language pack is coming, has come, waits for Wi-Fi or has no internet, and each language shows the state of its pack.

Going back
- A Back gesture from the left edge draws an open book, a notebook's papers and highlights, or a sheet from the foot aside, with what lies underneath in view.

iPhone and iPad
- With the page turn set to "Curl" the page curls under the finger, as on Android; an iPhone new to the app starts with "Curl".
- A new page colour spreads over the page from the place that was tapped.
- A notebook opened beside the book comes in with the book's page in view.
- A swipe back from the edge closes the page inside a screen first, such as the paper page of a new notebook.
- A large book no longer freezes the screen while it opens, and "Cancel" works.
- The bar after removing a book says that the book will be deleted with its notes.

E-ink
- Buttons have a black frame and square corners, neighbours are cells divided by a line, a pressed button turns black, the chosen one is bold over a thick line, and the switch is square.

## v1.3.8 — 2026-12-28

- A book closes onto its cover when it is left for the library: the cover shuts over the page and goes to the book's place on the shelf, in 600 ms.
- Back shows what lies underneath: a page of the library, the settings or the notebooks goes off the one it was opened over. On Android 14 and later and on iPhone and iPad the page follows the finger of the back gesture, and letting go early leaves it where it was.
- A notebook opened beside the book comes in from the edge in 340 ms and leaves in 260 ms; on a phone the pages under the tab strip push one another.
- Where two pages of a PDF or comic stand side by side, the bookmark button is marked when either has a bookmark, and a tap takes the bookmarks of both off.
- A text box left open on the page keeps its words on that page when the voice reading aloud turns it.
- The rows of a tablet's book list are there from the first frame when the library is shown.
- On black-and-white e-ink a highlighter of any colour draws the grey of its own lightness. Yellow, blue, green and pink keep the greys they had.
- On e-ink, with "Reduce motion" on, or when the device asks for less motion, nothing here moves.

## v1.3.7 — 2026-12-28

- Coming back to the library, covers that were already shown are drawn with their pictures on the first frame. They used to be drawn bare for a moment.
- On a phone, coming back from another book shows the head of the library, with that book in the "Continue" band. When the list was scrolled down the book used to vanish from its row with nothing on screen to show it.
- The quick note to the notebook and a text box written on the page keep what was typed on Back, on rotation, and when the app goes away. Their "Cancel" still throws the draft away.
- A book's cover opens in about a second, so the turn on its hinge can be seen.
- A notebook opens from its cover and the cover shuts when the notebook is left, landing on the notebook's cover on the shelf where that is on screen.
- A new highlight, underline, strike-through or wavy line is drawn over its words from the first to the last, in 450 ms.
- While a book is read aloud, the line under a finished sentence passes on to the next one in 300 ms.
- The pens come up one after another as the pen row opens on a phone, and a tablet's pen bar stretches out from the round button. The mark slides to the pen that is chosen. A stroke can start while the bar is still opening.
- On an Android phone that is new to the app the page turn is set to "Curl". A phone that had the app before keeps its setting.
- On e-ink, with "Reduce motion" on, or when the device asks for less motion, none of these move.

## v1.3.6 — 2026-12-28

- A note keeps what was typed however it is left: Back, a touch outside the card, "Close", rotation, or the app going away. It used to be kept only by "Done". After Back a phone shows "Note saved" with "Open".
- A bookmarked page has a ribbon at its top right corner on tablets too, in every format, and on the page that holds the bookmark where two pages lie side by side. A phone's ribbon is 24 by 38 dp now. On a colour screen it comes down in 280 ms when the bookmark is put on and goes up in 120 ms when it is taken off.
- With the page turn set to "Curl", the page curls under the finger that drags it on Android. Let go past the middle, or flick, and it turns; let go earlier and it falls back. A tap plays the whole turn in 450 ms. The iPhone and iPad keep their turn.
- On Android a new page colour spreads over the page from the place that was tapped, in 450 ms. The text does not move.
- On e-ink, with "Reduce motion" on, or when the device asks for less motion, none of these move.

## v1.3.5 — 2026-12-28

The library's shelf moves on a colour screen. On e-ink, with "Reduce motion" on, or when the device asks for less motion, it is drawn at once as before.

- When the order or the filter changes, the covers slide to their new places in 440 ms.
- A book added while the shelf is on screen comes down into its place and the others make room.
- A removed book leaves the shelf and the others close the gap. "Undo" brings it back to the same place.
- An empty library shows birds flying in over a rising sun, once, in 2.4 seconds. The buttons take taps from the start. A tablet's empty library has this picture above its card now; on black-and-white e-ink it is drawn in black lines.
- On black-and-white e-ink the yellow, blue, green and pink highlighter pens each draw a grey of their own on the page, the one shown beside the pen in the pen row. The strokes keep their colours for a colour screen.
- Changing a zone while a ready-made tap layout is on asks before it replaces a kept layout of one's own. "Cancel" leaves both as they were.

## v1.3.4 — 2026-12-28

Four things move on a colour screen. On e-ink, with "Reduce motion" on, or when the device asks for less motion, they change at once as before.

- A book opened from its cover: the cover rises from its place, fills the screen and turns on its hinge, with the page ready under it. It waits for the page, 1.5 seconds at most.
- The reader's menu comes up from the foot of the page in 200 ms and its buttons settle one after another; it goes down in 120 ms. The page under it does not move. The sheets of the library, the notebooks and the reader rise the same way.
- Coming back to the library from another book, the new book's band spreads out from its cover over the old one.
- The mark of a chosen option slides to the next one chosen, in choice rows and in the library's tabs. The choice applies on the tap.

## v1.3.3 — 2026-12-28

- On a phone, coming back from a book shows that book's card at the head of the library. The card used to stay out of sight above the covers until the list was pulled down.

## v1.3.2 — 2026-12-28

- A tap layout of one's own is kept when a ready-made one is chosen, and comes back when "Custom" is chosen again. Changing hands mirrors it either way.
- The tap layout that turns forward from everywhere is called "Always next" in the settings as well as on its own screen.
- The time left in a book is written bare, "9 min left", on the library's continue card, in the strip of open books and in the reader's list of open books.
- On a tablet, covers in the library have no reading line under them. The share read stays in the line of text below.
- The notebook shelf, the new notebook screen and the notebook's cover screen take the cover colour of the notebook opened last. Until a notebook has been opened they keep the colour of the book read last.
- On black-and-white e-ink, the highlighters in the pen row have lines of different greys, lighter to darker in the order yellow, blue, green, pink.

## v1.3.1 — 2026-12-28

- On a phone, removing a book from the library asks nothing: the book goes and "Undo" stands at the foot for ten seconds, and brings it back with its marks, notes and place. Tablets and e-ink still ask first. Several chosen books are removed and brought back together.
- With a book on its night page, the notes list shows each highlight darkened behind light words, as the page does.
- A notebook opened from a book on its night page shows black ink, the highlighter and the paper's lines light on the dark page. The strokes keep their own colour, and a PDF made from the notebook is on white paper.

## v1.3.0 — 2026-12-28

On a tablet:

- A colour tablet and an iPad wear the look of the phone: each book's cloth colours its bands, chosen rows and buttons in the library, the notebooks, the reader's menu and its pages, settings, search, statistics and the profile.
- Book and notebook covers, the page of a book being opened and the page line in the reader's menu are drawn at the sizes of the design.
- A chapter that ends on a single column in a two-column page has that column in the middle.

On e-ink:

- An e-ink phone and an e-ink tablet have the same layout as a colour screen. A colour e-ink screen keeps the colours; a black-and-white one shows each cloth as a grey and the four highlight colours as four greys. Shadows and motion stay off.
- A blue highlight is listed as blue in the notes list, and the colour filter is in the order yellow, blue, green, pink.

On a phone:

- With more than one book open, the library's top band can be swiped from one open book to the next, and "4 open" in the heading lists them. In a book, the book's name in the menu opens the same list; a book in it can be opened or closed from there.

Everywhere:

- Tap zones are set on a map of the page: tap a zone, then choose what it does from a list. Each ready-made layout has its picture, and "Custom" starts from the layout in its picture.

## v1.2.10 — 2026-12-27

On a folding phone:

- Opened out, the app wears the phone's look laid over the two halves: in the library the book being read and the shelves are on the left and the books on the right; settings show their list and the chosen page side by side.
- The reader's menu, the look page, what is done with chosen words and the pen's bar each lie in one row across both halves.
- A notebook beside a book has its pages one under the other and its own bar at the foot, with a cloth band between book and notebook. With three panes the contents stand at the left.
- Half folded and listening, the sentence being read is on the upper half and the keys are on the lower half.
- The outer screen shows the book being read with "Listen from where you stopped" and "Open the book".

## v1.2.9 — 2026-12-27

On a phone:

- The pen has a bar of its own along the foot of the page: pen, highlighter, eraser, undo, tools and "Done", with the saved pens in a row above it. "Tools" opens shapes, fill, text, lasso, line kinds and where the bar stands.
- A notebook's pages lie one under the other beside a cloth spine. The foot of the page has the notebook's name, the page count, "More", the keyboard and "Write". A chosen piece shows what can be done with it along the foot.
- Beside a book, a notebook opens under it with a grip to change the split and a mark to close it. A second book or the page's translation opens as a tab. Touching the notebook opens its own sheet.
- With the phone on its side, what is done with chosen words lies along the foot, the pen's tools stand in the bar at the right, and the question on leaving a book covers the whole screen.
- The shelf shows only the books the chosen filter leaves.

On an iPhone:

- Menus, sheets and the night and sepia pages reach the edges of the screen, also with the phone on its side.
- The sync page has the iCloud switch, the time of the last sync, "Sync now" and deleting the copy.
- A book shows its opening screen until the first page is drawn.
- Going back from a notebook leads to the notebook list.

Fixed:

- Text files in the old Turkish encoding opened with broken letters.

## v1.2.8 — 2026-12-27

On a phone lying on its side:

- The library shows the book being read on the left with "Continue", the books beside it, and a bar down the right edge for library, notebooks, search and "More".
- A book's page, the shelves, the notebook list, search and the questions follow the same layout.
- Settings show their list and the chosen page side by side, and one press of Back leaves them.
- Search inside a book lists its results in the sideways layout.

## v1.2.7 — 2026-12-27

On a phone:

- Lying on its side, the reader has a bar down its right edge with library, listen, notebook, pen and menu. The menu, the look page and listening open along the foot, and the contents stand in two columns.
- Held upright, the tour has four steps over a sample page and waits for "Next" at each.
- The Calibre catalogue's connection, list and book pages and the page for choosing folders again follow the phone's look.
- With no dictionary, the sheet says so and offers to add a dictionary file or to translate.
- A translation pack's question, its download and a failed download are drawn on the sheet, with a way to try again.
- "Open beside" lists what can stand beside the book. Once something is beside it, the sheet shows it with "Close", a way to change it and turning both together.
- The sheets for chosen words take the open book's colour.

## v1.2.6 — 2026-12-27

On a phone held upright:

- The library opens with the book being read and a "Continue" button, the last notebook under it, and the books below. A bar at the foot leads to the library, the notebooks, search and "More".
- A book's own page holds favourite, finished, shelf, send to a nearby device, share and remove. Shelves, sorting, what is shown, adding a book and the folder questions are pages and sheets of the same kind.
- Search looks through books, notes and notebooks together.
- The notebook list, a notebook's actions, sorting, the new notebook's name, cover and paper, the deleted notebooks and a notebook's pages follow the same look.
- Settings are a list of short pages with a search box. The profile, the reading statistics, the licences, the quick bar's page and the sheets about sync and nearby books are redrawn.
- The reading page's foot line has a plain menu sign and says "Chapter: 2 min".
- In the reader, the open books, sharing and export, reading settings, the question on leaving, a mark's sheet, the book's source, scanning for text, the book map and the text encoding are sheets or whole pages.
- "When the screen turns off" moved from the look page to the reading settings.
- Short notices appear in a strip at the foot of the page and leave after ten seconds.

## v1.2.5 — 2026-12-27

On a phone:

- The dictionary opens as a sheet named after the word, with its meanings as a list.
- A footnote opens as a sheet with its text in the book's type, and can be copied or added to a note.
- Correcting how a name is read aloud is a sheet over the page, with a box to write the name as it sounds.
- With the night page, the menus and sheets are dark too.
- While a book is read aloud, a bar at the foot holds back, pause and forward. Its page "Speed and voice" sets the speed, the voice and when to stop.
- A touch on either language of a translation lists the languages to choose from.
- A note to chosen words is written on a page of its own, by keyboard or by hand. An existing note shows the way to its place in the book and can be deleted there.
- A PDF page is cropped with a frame: pull a corner or a side, move the frame by its middle, and choose whether odd and even pages are cropped apart.

Fixed:

- On Android, "Copy" in a footnote copied nothing.
- On iPhone, a PDF that was cropped, toned, or shown on a sepia or night ground opened to an empty page until the screen was touched.

## v1.2.4 — 2026-12-27

- On a phone, choosing words opens a sheet at the foot of the screen: the kinds of mark, the colours, and dictionary, translate, note, notebook, copy, listen, search and share as one grid. If the chosen words are low on the page, the sheet opens at the top instead.
- The dictionary, the translation and a note open as sheets too, with a cross at the top to close them.
- The translation sheet names its two languages in words.

## v1.2.3 — 2026-12-27

- On a phone a finger writes while the pen bar is folded. Before, the pen looked out but drew nothing.
- A line can begin at the very edge of a page: one begun in the margin starts where it reaches the text, and on an iPhone the swipe from the left edge no longer puts the pen away.
- On an iPhone the handwriting stays on its page while the page is turned, instead of vanishing a moment before.

## v1.2.2 — 2026-12-26

- On a phone "More" in the reading menu is a list with a sign on each row: write in the book, place in the book, side by side, open books, share and export, reading settings, close the book.
- Themes are tiles to touch. Under them you choose whether the look is for every book or this one, keep the look under your own name, delete a kept one, reset the book's look, or make it the look of new books.
- "Place in the book" is a page of its own: type a page number and see which chapter it is in before you go, drag along the book's line, or go back to where you were after a jump.
- On the book's line a highlight is a yellow dot, a note an open square and a bookmark a diamond.
- The first page of the look fits its rows without wrapping, and the menu's pages have the same side margin.

## v1.2.1 — 2026-12-26

- On a phone the place in the book is a thick line that fills in the book's colour, with a round thumb to drag. The chapter marks are gone from it.
- The shadow over the reading menu is lighter and no longer cuts the last line of the page.
- A chapter whose name is only "Unknown" is not named in the menu.
- A page of the look reaches the foot of the screen. Alignment and columns are one row each, and hyphenation, paragraph indent and the publisher's style are switches.
- A phone's rows of choices lie on a grey band, with the chosen one on a wash of the book's colour.

## v1.2.0 — 2026-12-26

- On a phone a book's contents open on a whole page, with tabs for chapters, bookmarks and notes. The chapter you are in is marked, and a bookmark is deleted with one touch and can be put back.
- The search finds as you type and shows two lines around each place it finds.
- Notes show the marked words in their colour, with what you wrote to them. They can be narrowed by kind, colour and chapter, and chosen together to delete or export.
- A PDF's look on a phone has tiles for how the page is laid out, sliders for contrast and sharpness, and a page for direction and reset.
- A PDF whose type is small on a phone offers to crop its margins or to be read as text.
- Bookmarks and notes are marked on the line that shows your place in the book.

## v1.1.12 — 2026-12-26

- On a phone the look of a book has a first page with the type size, the ground and two quick choices, and the type settings on a page behind it. The book's page changes behind them as you touch.
- After a jump from the contents or a link, the foot of the page offers the page you came from, for three turns.
- A book that is opening shows its cover and name, and can be given up.
- A phone has one choice for how long the screen stays on: the phone's own time, always, or a number of minutes.
- A PDF page read from its picture says that there may be mistakes and offers the original page.

## v1.1.11 — 2026-12-26

- On a phone the reading menu is one panel at the foot of the page, and the page under it no longer moves. The way back, search, the pen and the bookmark stand in one row.
- A bookmark is set and removed from the menu with one touch, and a ribbon marks its page.
- The foot of the page says Menu and how long the chapter still takes. The clock and battery are a setting there, off on a phone.
- The menu's first row names the book and the chapter. Side by side and the open books are under More.

## v1.1.10 — 2026-12-26

- A book has a colour, taken from its cover: it stands behind the book you read last, under its cover on the shelf, under its tab and on the pen button. On e-ink there is no such colour.
- On phones and colour tablets covers and notebooks cast a shadow, and the two cards at the head of the library lie on cloth.
- Words are plainer: Page instead of Position, Open in another app, type weights by name. The look panel says whether its settings are for this book or for all. Turkish speaks to one reader.
- A dimmed button says why: Choose a book first in the selection bar, and the limit under the genres.
- iPhone and iPad: a swipe in from the left edge goes back.
- The names under the listening buttons are set smaller where they do not fit, instead of being broken in two.

## v1.1.9 — 2026-12-26

- Back closes what was opened last: the menu, the pen, the page beside the book, then the book. In the library it closes an open window, a sheet, a shelf or a filter before it leaves the app.
- A touch outside closes the library's sheets and no longer opens the book behind them. Long sheets scroll, on a phone held sideways too.
- A button that cannot be used says why under its field, and the library's messages have a row of their own at the foot.
- The search fields of the library and of the settings can be cleared with one touch.

## v1.1.8 — 2026-12-26

- Phones and colour tablets have a new look: a white ground, a typeface of the app's own and a shadow under what rises over the page. E-ink screens look as before.
- The main button of a screen is filled, and on a phone small buttons, such as the daily goal's and the translation languages', are easier to hit.
- Android: Settings have an E-ink screen switch for readers other than BOOX. It keeps the e-ink look and stops motion.
- Android remembers the highlight colour picked last after the app is closed, and a library with no books left says so.
- iPhone: a quick note goes to the notebook chosen on its card, and the selection ends once books are moved to a shelf.
- Back leaves a book that is still opening, also where leaving is asked about first.

## v1.1.7 — 2026-12-26

- The page's translation offers Try again after a failure, and a language pack that cannot come says so instead of waiting for ever.
- A language the translation does not know is called by its name. The pen button keeps off the translated words.
- The grey mark of translated words goes when the card is closed.
- What the library has to say, such as a book that did not come from a nearby device, stands in a box over the books. A file written out is announced once, with its name whole.
- A book taken from a nearby device a second time is not added twice.
- iPhone: setting a PDF's words anew is no longer offered, as it did nothing there, and About lists the libraries the iPhone app is built on.

## v1.1.6 — 2026-12-26

- On a phone the pen bar shows a pen, the eraser and undo at once, and the tool in hand is always in sight.
- A quote waiting for its place in a notebook says so on two short rows, not on half the page.
- The question before a notebook is deleted for good, and the one before a book leaves the library, show all their words.
- On a phone the live note has a row for its notebook's name, and the top bar shows the book being read when two are open.
- The selection's menu keeps off the listening bar.
- Android: the home screen cards fit their size. Titles are whole, and a book without a cover shows its title in whole words.
- iPhone: small widgets have room for their titles.

## v1.1.5 — 2026-12-26

- The area eraser clears what it went round, however often the line circles it and wherever its ends cross.
- iPhone and iPad: a notebook's name is typed in the system's own text field, so an Apple Pencil can write it.
- On a phone the library's bars and sheets, notes, touch zones and the Calibre window fit the screen, and the search box stays above the keyboard.
- On a phone held sideways the selection menu stays off the words.
- A new fill takes the place of the old one.
- Android: where a hyphen does not fit at a line's end, it is drawn after the last letter.

## v1.1.4 — 2026-12-25

- The titles of open books stand in the top bar, with an arrow and a count for those out of sight.
- On a phone held sideways the menu lies along the right side and the pen bar along the foot of the page.
- EPUB pages are numbered by the screens you turn, on Android and iPhone.
- The curl turns the page over like a sheet of paper. A slide moves the old page off the new one.
- A mark, a note or a quote opened from a list lights up for a moment on its page.
- A tap at the side of a long highlight turns the page. A second tap on the highlight opens the menu.
- Menus close when the page turns, and messages leave by themselves.
- Notebooks have the book's shapes, with their line styles and the fill. The fill's colours fold once an area is filled.
- A notebook exported to PDF has one page for each of its own and looks as it does on screen.
- The ballpoint, pencil, charcoal and brush are as thick as the fountain pen at the same number. On BOOX its own brush still swells with pressure. Strokes already written keep their width.
- A line drawn with a finger stays when the pen comes near right after it.
- Dragging the divider closes the page it is let go over, and the pages keep their size until then.
- When you choose a folder, Fumiha asks once whether books put in it later should be added too. It says which files it could not read.
- Synced books whose file is not on this device show in the library, marked as not on it.
- Reading times are part of sync. On iPhone and iPad, iCloud and Google Drive can be on together.
- Android: the natural voice is made faster, a chapter is prepared sooner on a slow phone with the minutes left shown, and the volume keys set the voice while a book is read aloud.
- BOOX: with your permission, asked for once, the device's sleep time follows the reading sleep timer while a book is open and is put back when you leave it.
- BOOX: the light sliders move when the light is set from the edge of the screen.
- iPhone: handwriting in an EPUB stays with its words, as on Android.
- iPhone: a search hit, a mark, a bookmark and the last reading place open on the screen with their words.
- iPhone: picking words no longer turns the page under the finger, and one menu shows, clear of the words.
- iPhone: alignment, indent and the other text layout settings work, and so do the sleep timer, the page direction of a PDF and rows or vertical lines in a Japanese book.
- iPhone: a book read from the right turns the same way by tap, swipe and slider.

## v1.1.3 — 2026-12-23

- Handwriting on an EPUB stays with its text on Android: a stroke on a word or in the margin moves with that word when a side page opens, the divider is dragged, the type changes size or the screen turns. Strokes written before this version, and strokes far from any line, stay in the layout they were written in.
- An EPUB stays on the words it showed when a page beside it opens or closes on Android. It could land a page further on.
- An EPUB's handwriting shows when the book opens in the middle of a chapter. It was missing on some openings of 1.1.2.
- BOOX: a fountain pen line keeps its width when the pen lifts, a ballpoint writes one even width however hard it is pressed, and the pencil and the charcoal have different grains. Lines already written change with them.
- BOOX: the pen bar folds as the pen nears the page.
- The pen bar decides for the finger on every device. Open, a finger writes with the pen in hand, on BOOX too. Folded with the round button, a finger turns pages and opens the menu while a stylus still writes.
- BOOX: the stylus presses the round pen button.
- Side by side, a touch on either page closes the menu, and Back closes the menu before the pen. The round pen button also shows while the menu is open.
- The divider closes the page it is dragged over and the other one stays: a book, a notebook or one of two notebooks.
- Picking words beside another page no longer moves the page under the finger.
- A notebook sheet has equal space above and below on large screens and no longer moves when the top bar opens.

## v1.1.2 — 2026-12-23

- The reader's menu has four pages at the bottom: Contents, Appearance, Side by side and More. The top bar holds back, the title, Listen and Notebook. Screen settings (refresh, light, sleep timer) are in Appearance.
- The round pen button opens the pen bar with one tap, and the bar stays open while writing.
- Any book opens beside any other: EPUB, PDF and the other formats in any pairing. Each book keeps its own place, look, marks and handwriting; the menu belongs to the page touched last, and the status line splits at the divider.
- "This book" shows two pages of one book: a PDF's next page beside it, turning together; an EPUB as two columns in landscape and upright on pages at least 960 dp wide.
- The notebook uses the same frame: Pages, Appearance, Side by side and More, with only back and the name on top. Its pen bar starts with Select and Text.
- A notebook opens beside another notebook. Each saves to itself.
- The notebook sheet is centred in its pane.
- With the pen bar open a finger writes on any page it touches; pages turn and menus open when the bar is closed. On BOOX only the stylus writes. On iPad the system's pencil-only setting is followed.
- An EPUB page shows its handwriting however the page was reached, and in the frame its text appears in. A stroke written right after a page opens can be undone.
- An EPUB lays itself out again after its pane changes width, so dragging the divider no longer leaves clipped text.
- The pen bar stays open through a rotation, a resized window and a dragged divider.
- iPhone: a page is no longer blank after choosing a side book, swapping the halves or turning the phone; a PDF's second page is drawn at once; the pen bar fits the screen; "Go back" follows a slider or a typed page number, and a typed page opens that page.
- A slider moves only when the finger moves along it.

## v1.1.1 — 2026-12-22

- Foldables: the book and notebook divider sits on the fold, a table posture shows the page above the fold and the read-aloud controls below, a phone folding in three stands three panes side by side, and a flip phone's cover shows the sentence being read.
- iPad: an EPUB lies as two pages on a wide screen, a notebook opens in a window of its own beside the book, and the Apple Pencil's double tap, squeeze, roll and hover are followed.
- Turn pages, find, take notes and jump between quotes from the keyboard.
- Write on the book and the notebook beside it with one pen menu; on BOOX with one pen session.
- The old drawing pane is gone; what was drawn in it now stands in the book's notebook.
- A short guided tour on sample data, shown through the real reader.
- The question about sync comes with the library's first frame or not at all in that run.
- The device's own sleep countdown ends with the reading sleep timer.
- On iPhone, a PDF highlight is drawn as one piece and opens its tools when tapped.
- Fixes for page turns while listening, swipes, marks, deleting, shelves and messages.

## v1.1.0 — 2026-12-21

- Sync with Google Drive on iPhone and iPad too, once an iOS client id is set; iCloud or Drive, never both.
- Give the shared modules permanent package names.
- Move the PDF code into its own module, and the BOOX pen and screen code into another.
- Split ink and notebooks into their own modules, with a sample app that writes in a notebook.

## v1.0.4 — 2026-12-21

- Read a scanned PDF whose outline names every page as a book without chapters, and keep real one-page chapters.
- Let the contents list scroll to its end.
- Add top and bottom page margins for flowing books, with screens that end on whole lines; books keep their layout and ink until the margins are changed.

## v1.0.3 — 2026-12-21

- Add a reader profile: name, photo, a short bio, favourite genres, an accent and a reading summary, carried through sync.
- Count the reading streak over the past year, the same way on every device.
- On iPhone, count only the screens of a chapter that hold text, so no chapter ends on a blank screen.
- Store the reading percent the menu shows, so the library card agrees with it after a relaunch.
- Find the previous sentence of the one-sentence view by its place, not by its words.
- Let selection handles drag freely on iPhone, and show the book cover on the lock screen while reading aloud.
- On BOOX, open only the hidden system calls the pen and screen need.

## v1.0.2 — 2026-12-20

- Hold the cover until a flowing book's first page is drawn, so no blank page shows while a book opens.
- Open EPUBs faster: warm the web view while the library is idle, keep each book's positions, and lift the cover sooner.

## v1.0.1 — 2026-12-20

- Keep the reading position, the reading percent and chapter numbers in one place on iOS.
- Keep EPUB ink on the screen it was written on, and ask before a layout change hides a chapter's ink.
- Read the next page's text before the page ends, keep reading while a sentence is reworded,
  and leave page heads and hidden word breaks out of the text read aloud.
- Let Back put an open selection or tool away before leaving the book.
- Keep the page with the voice while the notification prompt is up.
- Offer the same screen sleep times in Settings and in the reader.
- Number PDF chapters by the top-level outline and drop file labels from their names.
- Count only active time as reading, and list each span's own books.
- Read EPUB chapters on first use and show a chapter as soon as it is laid out.
- Use one name for the library everywhere; say today, small sizes, voices and percents plainly
  and in the app's language.
- Bring the READMEs and docs up to 1.0.0 and give the widget extensions a display name.

## v1.0.0 — 2026-12-19

- Ship Drive sync on Android and iCloud sync on Apple devices; a release is not built without the Google client.
- Offer sync only over the library, name only the device's own provider, and ask before deleting the synced copy.
- Prepare a chapter's speech as media processing on Android 15.
- Give the iPhone app iCloud and leave to join a sender's hotspot.
- Show the word a search found, and as many results as fit; keep quoted words whole in the list of marks.
- Leave the veil off dialogs on e-ink; say when a device holds the screen's direction.
- Record the four decisions for 1.0.0 and the account steps they need.

## v0.11.0 — 2026-12-19

- Keep the EPUB engine behind one thin layer.
- Offer sync once, the first time there is somewhere to sync to.
- Gather sync into one screen in Settings.
- Ask to show notifications when speech first starts.
- Declare the permission that joining a sender's hotspot needs.
- Check every file of the natural voice against its checksum.
- Let the iOS app build under Swift 6.
- Prepare the store documents: privacy policy in Turkish and English, data safety
  answers, foreground service declarations, this changelog and a release checklist;
  correct them against the code.
- Name formats and voices by what they are in comments.

## v0.10.11 — 2026-12-19

- Keep the licence notices in one file.
- Tidy the edges of sending a book nearby.
- Let the place saved last stand in a sync.
- Seal the Drive sign-in token on the device.
- Drop a storage flag that no longer does anything.

## v0.10.10 — 2026-12-19

- Save what was written last when the reader is closed.
- Unpack no more of a ZIP entry than it says it holds.
- Send a book over Multipeer sealed under the code's key on iOS.
- Test a sync from end to end, and drop the copy nothing read.
- Open Settings from the library on iPhone, not the last book.
- Lay EPUB and text books out in pages on iPhone.

## v0.10.9 — 2026-12-19

- Keep a sync from removing what it could not see.
- Seal each nearby connection under a key of its own.
- Show an EPUB page without waiting for the pages beside it.
- Keep EPUB ink on the screen it was written on.
- Ask before taking a book a link offers.
- Cover the whole page with the one-sentence view.
- Let the notebook's pen bar scroll where it does not fit.
- Write out the choices of a crowded setting instead of cutting them.
- Bring the shared nearby rules into the iOS share file.

## v0.10.8 — 2026-12-19

- Keep the motion at the screen's frame rate on a mid-range phone.

## v0.10.7 — 2026-12-19

- Move notebook pages and the pen bar softly, and show where the Pencil will write.

## v0.10.6 — 2026-12-19

- Let listening move softly, and answer the finger on the iPhone.

## v0.10.5 — 2026-12-19

- Turn pages with a slide or a curl, and bring marks up softly.

## v0.10.4 — 2026-12-19

- Open a book by growing its cover into it.

## v0.10.3 — 2026-12-19

- Bring the shared UI's paper test up to date.
- Lay down how things move, and a way to keep them still.

## v0.10.2 — 2026-12-19

- Stop reading aloud at the chapter's end, the voice fading.

## v0.10.1 — 2026-12-19

- Show one sentence at a time on e-ink and in vertical Japanese.

## v0.10.0 — 2026-12-19

- Listen one sentence at a time.

## v0.9.5 — 2026-12-19

- Send a book nearby with no Wi-Fi around.
- Send a book between an iPhone and an iPad with no network, over Multipeer.
- Stop taking mobile data for a local network when sending nearby.
- Write percentages in the app's language on iOS.

## v0.9.3 — 2026-12-19

- Merge two devices' libraries for sync.
- Sync with the reader's own folder in Google Drive.
- Sync the iPhone and iPad through the reader's own iCloud.
- Make QR codes on the device, without a library.
- Send a book to a nearby device on the same Wi-Fi.

## v0.9.0 — 2026-12-19

- Set out which features Android and iOS have, the Watch and widgets included.
- Number the shared form of marks, notebook pages and backups.

## v0.8.3 — 2026-12-19

- Check Turkish, English and Japanese for missing strings, and fill the gaps.
- Build the iPhone app unsigned in CI and check the translations there.

## v0.8.2 — 2026-12-19

- Keep labels whole with the system's type at 130% and 200%.

## v0.8.1 — 2026-12-19

- Keep the phone's pen bar to one short column of the tools used most.

## v0.8.0 — 2026-12-19

- Draw marks light grey on a black-and-white e-ink screen.
- Speak of the EPUB engine in comments without naming it.
- Name a writing-mode test for the EPUB engine without naming it.

## v0.7.3 — 2026-12-19

- Open a chapter of vertical lines at its start and follow its pages.

## v0.7.2 — 2026-12-19

- Hold the New tag in the cover's corner, small, as on the device's shelf.
- Give the widget's books a thicker reading bar and two lines of title.

## v0.7.1 — 2026-12-19

- Share the tab bar by the titles' length and show a whole title when held.
- Name the light button for the screen where there is no front light, and frame the open one.

## v0.7.0 — 2026-12-19

- Keep the pen in the status row on phones, off the text.
- Open the selection menu above the selection.

## v0.6.7 — 2026-12-18

- Grow the pen mark into the pen button at a touch on phones.
- Read the Android and iOS version from one file.
- Leave the prototype screens out of the release app.
- Keep the pen bar open when the pen that opened it lifts away.

## v0.6.6 — 2026-12-18

- Show a small pen mark on phones instead of hiding the pen button.
- Compile Fumiha's own code ahead of time from a baseline profile.

## v0.6.5 — 2026-12-18

- Add a companion Apple Watch remote app for turning pages.
- Improve the Watch previous button and the remote's response speed.
- Add Watch reading-statistics complications and a Smart Stack widget.
- Keep the daily reading goal on the iPhone and the Watch.
- Keep the page an iPhone book was left at in the shared book.

## v0.6.4 — 2026-12-18

- Prepare the iOS app and widgets for TestFlight.
- Add a daily reading goal to the statistics screen.
- Write a percent sign once in the shared labels.

## v0.6.3 — 2026-12-18

- Align paper templates and software ink on iOS.
- Wire the remaining reader actions, undo restore and quote relinking on iOS.
- Share the Scrapbook and Notebook Shelf screens across platforms.
- Add Open-In document types and Turkish OCR repair on iOS.
- Add the WidgetKit extension and `fumiha://` deep-link routing.

## v0.6.2 — 2026-12-18

- Improve iOS sentence-by-sentence read-aloud and prefer the best installed voices.
- Match Android for CBR, fonts, exports, licences and preferences on iOS.
- Complete shared reader parity actions and persistence on iOS.

## v0.6.1 — 2026-12-18

- Share the Calibre catalog, selection menu, dictionary and translation cards.
- Browse OPDS and download books with server-scoped Calibre authentication on iOS.
- Share PDF layout geometry, text selection and scanned-page annotation.
- Follow the spoken sentence and keep manual crops per book on iOS.
- Import StarDict and TSV dictionaries and run Apple Translation on iOS.

## v0.6.0 — 2026-12-18

- Share the engine, data and Compose UI between Android and iOS.
- Add the iOS app shell, PDFKit rendering and on-device Vision text recognition.
- Read aloud on iOS and capture Apple Pencil pressure and tilt.
- Add native iOS EPUB, TXT, FB2, MOBI, CBZ and DjVu readers.
- Persist iOS notebooks, marks, preferences and reading statistics.

## v0.5.9 — 2026-12-18

- Set pairs upright in vertical text, add hide-furigana, and clean up visible page text.

## v0.5.8 — 2026-12-18

- Turn the pages of manga and right-to-left PDFs towards the left.

## v0.5.7 — 2026-12-18

- Look Japanese words up by their dictionary form.
- Import Yomitan dictionaries.

## v0.5.6 — 2026-12-18

- Read Japanese text files as books of vertical lines.

## v0.5.5 — 2026-12-18

- Read Japanese aloud in breaths that end at its own stops.

## v0.5.4 — 2026-12-18

- Leave furigana out of reading aloud and search.

## v0.5.3 — 2026-12-18

- Lay a book in vertical lines when its styles say so.

## v0.5.2 — 2026-12-18

- Page vertical books by whole lines.

## v0.5.1 — 2026-12-18

- Turn pages towards the left in right-to-left books.
- Translate the four labels that stayed Turkish.

## v0.5.0 — 2026-12-18

- Recognise scanned pages again with the new letter checks.
- Refresh PDF reflow after OCR and keep tap zones active on scanned cards.

## v0.4.7 — 2026-12-18

- Reconstruct PDF paragraphs, headings and figures for reflow.
- Show reflowed PDF pages inside the main reader view.
- Add PDF reflow layout and typography controls to Look.

## v0.4.6 — 2026-12-18

- Adapt PDF auto-crop to paper tone and scanner borders.
- Default phone PDFs to auto-crop and fit-width with overlap stepping.
- Split two-page landscape PDF scans into cropped halves.

## v0.4.5 — 2026-12-18

- Break Turkish words at the end of a justified line.
- Align short EPUB lines to the start edge.
- Use phone-friendly defaults and keep the pen button off text.

## v0.4.4 — 2026-12-18

- Prepare a chapter from its head, not only from this page.
- Show the book cover in the read-aloud notification.

## v0.4.3 — 2026-12-17

- Leave the Intel 64-bit MMKV out of release builds.
- Restore misread Turkish letters and mid-sentence dotless i in OCR.
- Tell a dotless i by its missing dot in OCR.
- Speak every sentence in one breath.

## v0.4.2 — 2026-12-17

- Use shared PDF line snapping and consistent pressure strokes.
- Share Turkish OCR repairs, pronunciation matching and quote relinking.
- Share notebook pages, the shelf and the template picker.
- Preserve saved pronunciations with initials and apostrophes.

## v0.4.1 — 2026-12-17

- Keep the pen strip beside its button and fit settings to the available width.
- Keep dark and pale pen samples visible without a white pill.
- Keep ink written over white on top of it.
- Undo a multi-stroke eraser gesture as one edit.
- Keep the page stable and hide the pen and footer while reader cards are open.
- Keep the book sheet's buttons whole on a phone.

## v0.4.0 — 2026-12-17

- Make the natural voice on all of a phone's cores.
- Let the faster voice be fetched by hand on a metered connection.
- Ask once for the faster voice where it cannot come by itself.
- Show a voice download's progress under the library.

## v0.3.5 — 2026-12-17

- Draw a sideways page's strokes where they were written.
- Draw each pen as itself where there is no BOOX pen engine.
- Show the papers on their side for a sideways notebook.
- Keep a pen tip's name whole on a phone.

## v0.3.4 — 2026-12-17

- Name the papers in the language of the screen.
- Add isometric and hexagonal paper.
- Make a notebook of every page of a PDF.
- Make planners with a page for each day or week.
- Let a notebook's paper reach pages that have their own.
- Say a failed import in the language of the screen.
- Turn notebook pages on their side and release pages no page stands on.

## v0.3.3 — 2026-12-17

- Keep the bars hidden while a notebook menu is open.
- Keep a book's whole title under a phone's cover.

## v0.3.2 — 2026-12-17

- Make every sentence alone again.
- Keep prepared speech where the system does not sweep.

## v0.3.1 — 2026-12-16

- Have a sentence ready before the one ahead of it ends.
- Write a phone's choices smaller rather than break a word.
- Leave a phone room for the papers of a new notebook.
- Split a phone's screen one above the other by default.
- Give the author and the page each a line under a phone's covers.

## v0.3.0 — 2026-12-16

- Look for the position as the reader shows it now.
- Show the page a book was left at in the library.
- Restore Turkish letters the text recognition misreads.
- Restore the dotless ı of scanned Turkish pages with a dictionary.
- Skip the library walk-through outside the screenshot script.
- Let the media controls test run on a fresh install.

## v0.2.4 — 2026-12-16

- Keep a phone's navigation keys off the reader's menu.
- Leave what is ready out of the time a chapter takes to prepare.

## v0.2.3 — 2026-12-16

- Give Gradle the memory the release app needs.
- Keep a slow device making speech for as long as it is read to.

## v0.2.2 — 2026-12-16

- Bring the Android build tools up to date.
- Test on Android 10 as well, and build the release app in CI.
- Let the natural voice be heard sooner, and as it was made.

## v0.2.1 — 2026-12-16

- Build with Kotlin 2.4.

## v0.2.0 — 2026-12-16

- Use a pause to make the sentences that come next.
- Read a PDF's own words before Android 15.

## v0.1.4 — 2026-12-16

- Find recognized pages again after the phone restarts.
- Keep the speech that was made, and show which languages the voices read.
- Let the natural voice run on from one sentence to the next.
- Offer every speech engine on the device.

## v0.1.3 — 2026-12-16

- Let a phone's navigation keys leave again and keep the bars clear of its corners and camera.
- Keep the voices page open when an engine names two voices alike.
- Read a book aloud in the language it is written in, not the phone's.
- Show reading speeds and the place in the book in full on a phone.
- Show the sentence being read and the reader's marks on a night page.
- Show a saved reading speed as 1.2, not a long float.
- Let the natural voice read when the device has none for the book's language.

## v0.1.2 — 2026-12-16

- Fit the natural voice to the device's speed and prepare chapters ahead of listening.

## v0.1.1 — 2026-12-16

- Fit the library to phones, upright and on their side.
- Keep a setting's button beside its name on narrow screens.
- Line notebook covers up with their titles and give low screens one bar.
- Give the reader's menu, columns and split view a layout for phones.
- Write down how the screens adapt to their size.

## v0.1.0 — 2026-12-16

The first release: a library, reader and notebook built around the pen.

- Library: folder scanning, covers, shelves, search, filters, recent and favourite books,
  reading position, and Android home-screen widgets.
- Reader: PDF, EPUB, CBZ, CBR, TXT, FB2, MOBI and DjVu; PDF crop, columns, contrast and
  whitening; EPUB fonts, spacing, margins and custom fonts; vertical Japanese; contents,
  bookmarks, page browser and search.
- PDF text: on-device OCR, text reflow, scanned-page search and selection.
- Notebook: study notebooks, quotes and citations relinked to their books, paper
  templates, handwriting with the device pen engine or Jetpack Ink, shapes, and PDF,
  Markdown and text export.
- Reading aloud: device voices and a natural ONNX voice, sentence tracking, and
  background playback with media controls.
- E-ink: BOOX display modes, full-refresh control, front light, pen presets and the
  firmware's own ink for every tool.
- Extras: Calibre catalog browsing and download, StarDict dictionaries, on-device
  translation, backup and restore, and Turkish, English and Japanese UI.
- Build and release: CI for the Android app and unit tests, release signing with a key
  kept outside the repository, and a test suite around the reader, notebook and library.

Every version above has a tag and a GitHub release of the same name.
