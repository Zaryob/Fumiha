package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JapaneseWordsTest {
    private fun assertBefore(terms: List<String>, wanted: String, other: String) {
        assertTrue("$wanted is missing from $terms", wanted in terms)
        val at = terms.indexOf(other)
        assertTrue("$wanted comes after $other in $terms", at < 0 || terms.indexOf(wanted) < at)
    }

    @Test
    fun endingThatWasNotPickedIsReadWithTheWord() {
        assertBefore(japaneseTerms("食べ", "ました。それから"), "食べる", "食べ")
        assertBefore(japaneseTerms("読ん", "でいる本"), "読む", "読ん")
        assertBefore(japaneseTerms("見", "ました"), "見る", "見")
        assertBefore(japaneseTerms("高く", "ない山"), "高い", "高く")
    }

    @Test
    fun irregularVerbsAreKnown() {
        val done = japaneseTerms("し", "ました")
        assertBefore(done, "する", "し")
        assertFalse("しる" in done.take(done.indexOf("する")))
        assertBefore(japaneseTerms("した"), "する", "しる")
        assertBefore(japaneseTerms("行っ", "た"), "行く", "行う")
        assertBefore(japaneseTerms("き", "ました"), "くる", "き")
        assertBefore(japaneseTerms("来", "ない"), "来る", "来")
    }

    @Test
    fun longChainsOfEndingsComeUndone() {
        assertTrue("食べる" in japaneseTerms("食べさせられたくなかった"))
        assertTrue("書く" in japaneseTerms("書かなければ"))
        assertTrue("話す" in japaneseTerms("話しません", "でした"))
        assertTrue("泳ぐ" in japaneseTerms("泳いで"))
        assertTrue("読む" in japaneseTerms("読めます"))
        assertTrue("待つ" in japaneseTerms("待って"))
    }

    @Test
    fun nextWordIsNotReachedFor() {
        assertEquals("日本", japaneseTerms("日本", "語を話す").first())
        assertEquals("本には", japaneseTerms("本", "には書いて").first())
        assertTrue("本" in japaneseTerms("本", "には書いて"))
        assertEquals("東京", japaneseTerms("東京、", "ですから").first())
    }

    @Test
    fun chineseIsLookedUpByItsLongestRun() {
        assertEquals(listOf("中国人", "中国", "中"), japaneseTerms("中国人").filter { it in setOf("中国人", "中国", "中") })
        assertEquals("中国人", japaneseTerms("中国人").first())
    }

    @Test
    fun otherWritingIsLeftAlone() {
        assertEquals(emptyList<String>(), japaneseTerms("kitap okudum"))
        assertEquals(emptyList<String>(), japaneseTerms("  "))
    }

    @Test
    fun aWholePickIsNotReadAsTheShorterWordItStartsWith() {
        assertBefore(japaneseTerms("食べ", "ました。", whole = true), "食べる", "食べ")
        assertEquals(false, "今日" in japaneseTerms("今日は晴れ", whole = true))
        assertEquals(emptyList<String>(), japaneseTerms("今日abc", whole = true))
    }
}
