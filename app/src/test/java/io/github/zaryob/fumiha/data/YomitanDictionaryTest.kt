package io.github.zaryob.fumiha.data

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class YomitanDictionaryTest {
    private fun terms(vararg banks: String): List<Pair<String, String>> {
        val added = mutableListOf<Pair<String, String>>()
        val terms = YomitanTerms { word, entry -> added += word to entry }
        banks.forEach { terms.read(it.reader()) {} }
        terms.finish()
        return added
    }

    @Test
    fun readsTheNameOfTheDictionary() {
        assertEquals("JMdict (English)", yomitanTitle("""{"revision":"1","format":3,"title":" JMdict (English) "}""".reader()))
        assertEquals(null, yomitanTitle("""{"format":3}""".reader()))
    }

    @Test
    fun tellsWordListsFromTheOtherFiles() {
        assertTrue(isYomitanTermBank("jmdict/term_bank_12.json"))
        assertFalse(isYomitanTermBank("term_meta_bank_1.json"))
        assertFalse(isYomitanTermBank("tag_bank_1.json"))
        assertEquals(listOf("term_bank_2.json", "a/term_bank_10.json"),
            listOf("a/term_bank_10.json", "term_bank_2.json").sortedBy(::yomitanBankNumber))
    }

    @Test
    fun filesAWordUnderItsWritingAndItsReading() {
        val added = terms("""[["食べる","たべる","v1 vt","v1",100,["to eat"],1358280,""]]""")
        assertEquals(listOf("食べる", "たべる"), added.map { it.first })
        assertEquals("食べる【たべる】\n(v1 vt) to eat", added[0].second)
        assertEquals(added[0].second, added[1].second)
    }

    @Test
    fun joinsTheSensesOfAWordEvenAcrossWordLists() {
        val added = terms(
            """[["かな","","","",0,["kana"],1,""],["本","ほん","n","",5,["book","volume"],2,""]]""",
            """[["本","ほん","ctr","",4,["counter for long things"],2,""],["本","もと","n","",1,["origin"],3,""]]""",
        )
        assertEquals(listOf("かな", "本", "ほん", "本", "もと"), added.map { it.first })
        assertEquals("かな\nkana", added[0].second)
        assertEquals("本【ほん】\n(n) book; volume\n(ctr) counter for long things", added[1].second)
        assertEquals("本【もと】\n(n) origin", added[3].second)
    }

    @Test
    fun readsStructuredGlossesAsPlainLines() {
        val gloss = """{"type":"structured-content","content":[
            {"tag":"ul","data":{"content":"glossary"},"content":[
                {"tag":"li","content":"to read"},
                {"tag":"li","content":["to ",{"tag":"span","content":"recite"}]}]},
            {"tag":"div","data":{"content":"examples"},"content":[
                {"tag":"ruby","content":["本",{"tag":"rt","content":"ほん"}]},"を読む"]},
            {"tag":"img","path":"a.png"},
            {"tag":"div","data":{"content":"attribution"},"content":"JMdict"}]}"""
        val added = terms("""[["読む","よむ","v5m","v5",9,[$gloss,{"type":"image","path":"b.png"},{"type":"text","text":"plain"}],7,""]]""")
        assertEquals("読む【よむ】\n(v5m) to read\nto recite\n本を読む\nplain", added[0].second)
    }

    @Test
    fun readsTheOlderRowsAndSkipsWhatIsNoWord() {
        val added = terms("""[["猫","ねこ","n","",3,"cat","feline"],["食べた","たべた","","",0,[["食べる",["past"]]],1,""],[1,2],"x"]""")
        assertEquals(listOf("猫", "ねこ"), added.map { it.first })
        assertEquals("猫【ねこ】\n(n) cat; feline", added[0].second)
    }

    @Test
    fun readsJsonOfEveryKind() {
        val read = JsonInput("\uFEFF { \"a\" : [ 1, -2.5e1, true, false, null, \"q\\\"\\u3042\\n\" ], \"b\" : { }, \"c\" : [ ] } ".reader()).value()
        assertEquals(mapOf("a" to listOf(1.0, -25.0, true, false, null, "q\"あ\n"), "b" to emptyMap<String, Any?>(), "c" to emptyList<Any?>()), read)
        val seen = mutableListOf<Any?>()
        JsonInput("[]".reader()).members(seen::add)
        JsonInput(" [ \"a\" , [ ] ] ".reader()).members(seen::add)
        assertEquals(listOf("a", emptyList<Any?>()), seen)
        assertThrows(IOException::class.java) { JsonInput("{\"a\":1".reader()).value() }
        assertThrows(IOException::class.java) { JsonInput("{}".reader()).members {} }
        assertThrows(IOException::class.java) { JsonInput("[".repeat(100).reader()).value() }
    }
}
