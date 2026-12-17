package io.github.zaryob.fumiha.engine

import java.text.Normalizer

/**
 * How names are said, for a voice that reads every word by the rules of the book's language: in a
 * Turkish book it made "Mişhel" of Michael. The voice is given the name as it sounds; the page, its
 * highlights and its search keep the name as it is written. What the reader wrote in [own] comes
 * before the list kept here, and holds in books of every language.
 */
class SpokenNames(val own: Map<String, String> = emptyMap()) {
    private val corrected = own.entries.associate { folded(it.key) to it.value }
    private val maxPhraseWords = (corrected.keys + turkishNames.keys)
        .filter { key -> key.any { !it.isLetter() } }
        .maxOfOrNull { key -> countWordSpans(key) }
        ?.coerceAtLeast(1) ?: 1

    fun apply(text: String, languageTag: String): String {
        val isTurkish = isTurkishLanguage(languageTag)
        if (corrected.isEmpty() && !isTurkish) return text
        val spans = collectWordSpans(text)
        if (spans.isEmpty()) return text
        val out = StringBuilder(text.length)
        var cursor = 0
        var i = 0
        while (i < spans.size) {
            val startSpan = spans[i]
            out.append(text, cursor, startSpan.start)
            var matchedEndIndex = i
            var replacement: String? = null
            val limit = minOf(spans.lastIndex, i + maxPhraseWords - 1)
            for (j in limit downTo i + 1) {
                // A saved pronunciation may include punctuation, as in "D. H. Lawrence".
                if (corrected.isEmpty() && !phraseJoinedOnlyBySpacesOrHyphens(text, spans, i, j)) continue
                val candidate = text.substring(startSpan.start, spans[j].end)
                val hit = lookupPhraseOrWord(candidate, isTurkish)
                if (hit != null) {
                    matchedEndIndex = j
                    replacement = hit
                    break
                }
            }
            if (replacement == null) {
                val single = text.substring(startSpan.start, startSpan.end)
                replacement = lookupPhraseOrWord(single, isTurkish) ?: single
            }
            out.append(replacement)
            cursor = spans[matchedEndIndex].end
            i = matchedEndIndex + 1
        }
        out.append(text, cursor, text.length)
        return out.toString()
    }

    /** How [name] is said where it differs from its spelling, or null. */
    fun reading(name: String, languageTag: String): String? {
        return lookupPhraseOrWord(name, isTurkishLanguage(languageTag))
    }

    private fun lookupPhraseOrWord(candidate: String, isTurkish: Boolean): String? {
        val plain = Normalizer.normalize(candidate, Normalizer.Form.NFC)
        corrected[folded(plain)]?.let { return it }
        if (!isTurkish) return null
        return turkishNames[plain] ?: turkishNames[unaccented(plain)]
            ?: turkishCapitals[unaccented(plain)]
    }

    companion object {
        /** The name alone out of what was selected: no quotes, stops or endings after an apostrophe. Empty when it is no name but a passage. */
        fun named(selected: String): String {
            val collapsed = buildString {
                var inSpace = false
                for (ch in selected) {
                    if (ch == '\u00ad') continue
                    if (ch.isWhitespace()) {
                        if (!inSpace && isNotEmpty()) {
                            append(' ')
                            inSpace = true
                        }
                    } else {
                        append(ch)
                        inSpace = false
                    }
                }
            }.trim { !it.isLetterOrDigit() }
            val apostrophe = maxOf(collapsed.lastIndexOf('\''), collapsed.lastIndexOf('’'))
            val stripped = if (apostrophe > 0 && collapsed.substring(apostrophe + 1).all { it.isLetter() }) {
                collapsed.substring(0, apostrophe)
            } else {
                collapsed
            }
            return stripped.takeIf { it.length in 1..60 && it.count { letter -> letter == ' ' } < 4 }.orEmpty()
        }

        private fun folded(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFC).trim().lowercase()
    }
}

private fun isTurkishLanguage(languageTag: String): Boolean =
    languageTag.substringBefore('-').substringBefore('_').lowercase() == "tr"

private data class WordSpan(val start: Int, val end: Int)

private fun isWordChar(ch: Char): Boolean =
    ch.isLetter() || ch.category == CharCategory.NON_SPACING_MARK || ch.category == CharCategory.COMBINING_SPACING_MARK

private fun collectWordSpans(text: String): List<WordSpan> {
    val spans = ArrayList<WordSpan>()
    var i = 0
    while (i < text.length) {
        if (!isWordChar(text[i])) {
            i++
            continue
        }
        val start = i
        i++
        while (i < text.length && isWordChar(text[i])) i++
        spans += WordSpan(start, i)
    }
    return spans
}

private fun countWordSpans(text: String): Int = collectWordSpans(text).size

private fun phraseJoinedOnlyBySpacesOrHyphens(text: String, spans: List<WordSpan>, first: Int, last: Int): Boolean {
    for (idx in first until last) {
        val gapStart = spans[idx].end
        val gapEnd = spans[idx + 1].start
        if (gapEnd <= gapStart) return false
        for (p in gapStart until gapEnd) {
            val ch = text[p]
            if (ch != ' ' && ch != '-') return false
        }
    }
    return true
}

/** Žižek and Zizek are one man. Letters Turkish has itself are left alone: Göte is not Gote. */
private fun unaccented(name: String): String = buildString {
    for (letter in name) append(
        if (letter in "çğıöşüÇĞİÖŞÜ") letter else Normalizer.normalize(letter.toString(), Normalizer.Form.NFD).first(),
    )
}

private val turkishNames: Map<String, String> by lazy {
    TURKISH_NAMES.split(';').associate { entry -> entry.substringBefore('=').trim() to entry.substringAfter('=').trim() }
}
private val turkishCapitals: Map<String, String> by lazy { turkishNames.entries.associate { it.key.uppercase() to it.value } }

/**
 * Names as Turkish readers say them. One that is also a Turkish word (Anne, Sade, Gide) stands here
 * only beside the rest of the name. Where a name is said in two ways, by the English and by the
 * French, the commoner has the bare name and the other its bearers.
 */
private const val TURKISH_NAMES =
    // First names
    "Michael=Maykıl;Mike=Mayk;Michel=Mişel;Michelle=Mişel;Michele=Mikele;Michelangelo=Mikelanjelo;Mitchell=Miçıl;" +
    "Charles=Çarls;Charlie=Çarli;Charlotte=Şarlot;Richard=Riçırd;George=Corc;Georges=Jorj;John=Con;Johnny=Coni;Jon=Con;" +
    "Johann=Yohan;Johannes=Yohannes;Jonathan=Conıtın;Joe=Co;Joseph=Cozef;Josef=Yozef;Josephine=Jozefin;James=Ceyms;Jim=Cim;" +
    "Jimmy=Cimi;Jack=Cek;Jackson=Ceksın;Jacques=Jak;Jacob=Ceykıp;Jakob=Yakop;Jake=Ceyk;Jane=Ceyn;Janet=Cenıt;Jason=Ceysın;Jean=Jan;" +
    "Jeanne=Jan;Jeff=Cef;Jeffrey=Cefri;Geoffrey=Cefri;Jennifer=Cenifır;Jenny=Ceni;Jeremy=Ceremi;Jerome=Cerom;Jerry=Ceri;Jessica=Cesika;Jesse=Cesi;" +
    "Joan=Coun;Joanna=Coanna;Jordan=Cordın;Jose=Hose;Juan=Huan;Jorge=Horhe;Joyce=Coys;Judith=Cudit;Judy=Cudi;Jules=Jül;" +
    "Julia=Culya;Julian=Culyen;Julie=Culi;Juliet=Cülyet;Julius=Yulyus;Jürgen=Yürgen;Justin=Castin;Andrew=Endru;" +
    "Angela=Encıla;Anthony=Entıni;Antoine=Antuan;Arthur=Artur;Ashley=Eşli;Benjamin=Bencamin;Bill=Bil;Blaise=Blez;" +
    "Brian=Brayın;Bryan=Brayın;Bruce=Burus;Camille=Kamiy;Catherine=Ketrin;Katherine=Ketrin;Kathleen=Ketlin;Christian=Kristiyan;" +
    "Christine=Kristin;Christopher=Kristofır;Chris=Kris;Claire=Kler;Claude=Klod;Craig=Kreyg;Cynthia=Sintiya;Daniel=Denyıl;David=Deyvid;Dave=Deyv;" +
    "Dennis=Denis;Denis=Döni;Diana=Dayana;Dorothy=Doroti;Douglas=Daglıs;Edouard=Edvar;Edward=Edvırd;Eileen=Aylin;Elaine=İleyn;" +
    "Eleanor=Elinor;Elizabeth=Elizabet;Emile=Emil;Emily=Emili;Emmanuel=Emanuel;Eric=Erik;Ethan=İtın;Eugene=Yucin;Eugène=Öjen;Evelyn=Evelin;" +
    "Francis=Frensis;Francois=Fransua;Françoise=Fransuaz;François=Fransua;Frederic=Frederik;Frederick=Frederik;" +
    "Friedrich=Fridrih;Gabriel=Gabriyel;Gerard=Jerar;Gilles=Jil;Giovanni=Covanni;Giuseppe=Cuzeppe;Giorgio=Corco;Grace=Greys;Graham=Greyım;" +
    "Guillaume=Giyom;Gustave=Güstav;Guy de Maupassant=Gi dö Mopasan;Harry=Heri;Heather=Hedır;Heinrich=Haynrih;Helene=Elen;Henri=Anri;" +
    "Henry=Henri;Herbert=Herbırt;Hugh=Hyu;Ian=İyan;Immanuel=İmanuel;Irene=Ayrin;Isaac=Ayzek;Isabelle=İzabel;Katie=Keyti;Kate=Keyt;Keith=Kit;" +
    "Kenneth=Kenıt;Kevin=Kevın;Kyle=Kayl;Laura=Lora;Laurent=Loran;Lawrence=Lorıns;Leonard=Lenırd;Lewis=Luis;Louis=Lui;Louise=Luiz;" +
    "Lucy=Lusi;Luke=Luk;Luc=Lük;Ludwig=Ludvig;Madeleine=Madlen;Marcel=Marsel;Margaret=Margırit;Marguerite=Margerit;Marie=Mari;Martha=Marta;Mary=Meri;" +
    "Matthew=Metyu;Maurice=Moris;Max=Maks;Megan=Megın;Nancy=Nensi;Natalie=Natali;Nathan=Neytın;Nicholas=Nikolas;Nicolas=Nikola;Nicole=Nikol;" +
    "Nietzsche=Niçe;Olivier=Olivye;Oscar=Oskar;Patricia=Patrişa;Paul=Pol;Pauline=Polin;Peter=Pitır;Philip=Filip;Philippe=Filip;Phillip=Filip;" +
    "Pierre=Piyer;Rachel=Reyçıl;Ralph=Ralf;Raymond=Reymınd;Rebecca=Rebeka;Rene=Röne;Roger=Racır;Ronald=Ronıld;Rose=Rouz;Russell=Rasıl;" +
    "Ruth=Rut;Ryan=Rayın;Samantha=Semanta;Samuel=Semyuıl;Sarah=Sara;Scott=Skat;Sean=Şon;Shaun=Şon;Shawn=Şon;Sharon=Şerın;Sigmund=Zigmund;" +
    "Simone=Simon;Søren=Sören;Soren=Sören;Sophie=Sofi;Stephanie=Stefani;Stephen=Stivın;Steven=Stivın;Steve=Stiv;Stephane=Stefan;Stuart=Styuırt;" +
    "Susan=Suzın;Suzanne=Süzan;Terry=Teri;Theodor=Teodor;Theodore=Tiyodor;Therese=Terez;Thomas=Tamıs;Timothy=Timoti;Tyler=Taylır;" +
    "Victor=Viktor;Vincent=Vinsınt;Virginia=Vircinya;Walter=Valter;Wilhelm=Vilhelm;William=Vilyım;Will=Vil;Wolfgang=Volfgang;Xavier=Zavyer;" +
    "Yves=İv;Yvonne=İvon;Zachary=Zekıri;Zoe=Zoi;" +
    // Writers, thinkers, scientists and statesmen
    "Althusser=Altuser;Andre Gide=Andre Jid;Apollinaire=Apoliner;Aquinas=Akinas;Arendt=Arent;Auster=Ostır;Austen=Ostın;" +
    "Bach=Bah;Bachelard=Başlar;Bacon=Beykın;Badiou=Badyu;Balzac=Balzak;Barthes=Bart;Bataille=Batay;Baudelaire=Bodler;" +
    "Charles Baudelaire=Şarl Bodler;Charles Peguy=Şarl Pegi;Charles Péguy=Şarl Pegi;Richard Wagner=Rihard Vagner;Thomas Mann=Tomas Man;Thomas Aquinas=Tomas Akinas;Baudrillard=Bodriyar;Beauvoir=Bovuar;Simone de Beauvoir=Simon dö Bovuar;Beckett=Bekıt;Beethoven=Bethofın;" +
    "Bentham=Bentım;Berkeley=Börkli;Boucher=Buşe;Bourdieu=Burdiyö;Brecht=Breht;Bronte=Bronti;Browning=Bravning;Byron=Bayrın;" +
    "Cambridge=Kembriç;Camus=Kamü;Carlyle=Karlayl;Cervantes=Servantes;Cezanne=Sezan;Chaplin=Çeplin;Chateaubriand=Şatobriyan;Chaucer=Çosır;" +
    "Chekhov=Çehov;Chomsky=Çomski;Chopin=Şopen;Churchill=Çörçil;Cioran=Siyoran;Coleridge=Kolriç;Comte=Kont;Conrad=Konrad;Corneille=Korney;" +
    "Darwin=Darvin;Daudet=Dode;Debord=Döbor;Debussy=Debüsi;Degas=Döga;Delacroix=Dölakrua;Deleuze=Dölöz;Derrida=Derida;" +
    "Descartes=Dekart;Dickens=Dikıns;Dickinson=Dikinsın;Diderot=Didro;Dostoyevsky=Dostoyevski;Dostoevsky=Dostoyevski;Doyle=Doyl;Dreyfus=Dreyfüs;" +
    "Dumas=Düma;Duras=Düras;Durkheim=Dürkem;Einstein=Aynştayn;Eisenhower=Ayzınhavır;Eliot=Elyıt;Eluard=Elüar;" +
    "Faulkner=Foknır;Feuerbach=Foyerbah;Feyerabend=Fayerabent;Fichte=Fihte;Fitzgerald=Ficcerıld;Flaubert=Flober;Foucault=Fuko;" +
    "Charles Fourier=Şarl Furye;Fourier=Furye;Freud=Froyd;Fromm=From;Galilei=Galiley;Gandhi=Gandi;Garaudy=Garodi;" +
    "Charles de Gaulle=Şarl dö Gol;de Gaulle=dö Gol;De Gaulle=Dö Gol;Gauguin=Gogen;Gautier=Gotye;Goethe=Göte;Gogh=Gog;Gramsci=Gramşi;" +
    "Guattari=Gatari;Guenon=Genon;Guizot=Gizo;Hawking=Hoking;Heidegger=Haydeger;Heine=Hayne;" +
    "Heisenberg=Hayzenberg;Hemingway=Hemingvey;Hobbes=Hobs;Hobsbawm=Hobsbovm;Hollywood=Holivud;Horkheimer=Horkhaymır;" +
    "Victor Hugo=Viktor Hügo;Hugo=Hügo;Hume=Hyum;Huntington=Hantingtın;Husserl=Huserl;Huxley=Haksli;Huysmans=Üismans;Ibsen=İbsen;Ionesco=Yonesko;" +
    "Jameson=Ceymısın;Jaspers=Yaspers;Jaures=Jores;Jefferson=Cefırsın;Jung=Yung;Keats=Kits;Kennedy=Kenedi;Keynes=Keyns;" +
    "Kierkegaard=Kirkegor;Koestler=Köstlır;Kubrick=Kubrik;Lacan=Lakan;La Fontaine=La Fonten;Lamartine=Lamartin;" +
    "Lamennais=Lamne;Lavoisier=Lavuazye;Leibniz=Laybnits;Levi-Strauss=Levi Stros;Lincoln=Linkın;Locke=Lok;" +
    "Lukacs=Lukaç;Luther=Luter;Luxemburg=Lüksemburg;Lyotard=Liyotar;Machiavelli=Makyavelli;Mallarme=Malarme;Malraux=Malro;Manchester=Mençıstır;" +
    "Mann=Man;Marcuse=Markuze;Marquez=Markes;Marx=Marks;Matisse=Matis;Maupassant=Mopasan;Merleau-Ponty=Merlo Ponti;Michelet=Mişle;Moliere=Molyer;" +
    "Monet=Mone;Montaigne=Monteny;Montesquieu=Monteskiyö;Mussolini=Musolini;Napoleon=Napolyon;" +
    "Newton=Nivtın;New York=Nüv York;Nixon=Niksın;Orwell=Orvıl;Oxford=Oksford;Pascal=Paskal;Blaise Pascal=Blez Paskal;Pasteur=Pastör;Peguy=Pegi;" +
    "Petrarch=Petrark;Picasso=Pikasso;Poe=Po;Popper=Popır;Proudhon=Prudon;Proust=Prust;Marcel Proust=Marsel Prust;Pythagoras=Pisagor;" +
    "Rabelais=Rable;Racine=Rasin;Reagan=Reygın;Renan=Rönan;Renoir=Rönuar;Ricoeur=Rikör;Rimbaud=Rembo;Robespierre=Robespiyer;" +
    "Rodin=Roden;Romain Rolland=Romen Rolan;Roosevelt=Ruzvelt;Rousseau=Ruso;Jean-Jacques Rousseau=Jan Jak Ruso;Jean-Jacques=Jan Jak;" +
    "Jean-Paul=Jan Pol;Jean-Luc=Jan Lük;Jean-François=Jan Fransua;Ruskin=Raskin;Marquis de Sade=Marki dö Sad;de Sade=dö Sad;" +
    "Saint-Exupery=Sent Egzüperi;Saint-Simon=Sen Simon;Saint Simon=Sen Simon;Sainte-Beuve=Sent Böv;Salinger=Selincır;George Sand=Jorj Sand;" +
    "Sartre=Sartır;Jean-Paul Sartre=Jan Pol Sartır;Saussure=Sosür;Schelling=Şeling;Schiller=Şiler;Schopenhauer=Şopenhavır;Schubert=Şubert;" +
    "Schumann=Şuman;Schumpeter=Şumpeter;Shakespeare=Şekspir;Shaw=Şov;Shelley=Şeli;Smith=Smit;Adam Smith=Edım Smit;" +
    "Sorbonne=Sorbon;Spengler=Şpengler;Stael=Stal;Steinbeck=Staynbek;Stendhal=Stendal;Strauss=Ştraus;" +
    "Swift=Svift;Taine=Ten;Thatcher=Teçır;Thoreau=Toro;Tocqueville=Tokvil;Tolkien=Tolkin;Toynbee=Toynbi;Trotsky=Troçki;" +
    "Twain=Tveyn;Valery=Valeri;Verlaine=Verlen;Voltaire=Volter;Wagner=Vagner;Wallerstein=Volırstayn;Washington=Voşingtın;Weber=Veber;" +
    "Whitehead=Vaythed;Whitman=Vitmın;Wilde=Vayld;Wilson=Vilsın;Winston=Vinstın;Wittgenstein=Vitgenştayn;Woolf=Vulf;Wordsworth=Vördsvört;" +
    "Wright=Rayt;Yeats=Yeyts;Zizek=Jijek;Slavoj Zizek=Slavoy Jijek;Emile Zola=Emil Zola;Zweig=Zvayg;Stefan Zweig=Ştefan Zvayg"
