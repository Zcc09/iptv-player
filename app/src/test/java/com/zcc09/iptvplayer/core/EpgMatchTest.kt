package com.zcc09.iptvplayer.core

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cases come from the user's real lineup and two real feeds (epgshare UAE + beIN),
 * not invented samples; the two guards at the end were observed false positives.
 */
class EpgMatchTest {

    private val aeFeed = mapOf(
        "Emarat.HD.ae" to "Emarat HD",
        "Abu.Dhabi.HD.ae" to "Abu Dhabi HD",
        "en:.Abu.Dhabi.TV.ae" to "en: Abu Dhabi TV",
        "Nat.Geo.Abu.Dhabi.HD.ae" to "Nat Geo Abu Dhabi HD",
        "Dubai.ae" to "Dubai",
        "Sama.Dubai.ae" to "Sama Dubai",
        "Dubai.Sports.1.ae" to "Dubai Sports 1",
        "en:.Abu.Dhabi.Sports.HDR.ae" to "en: Abu Dhabi Sports HDR",
        "One.TV.ae" to "One TV",
        "MBC.1.ae" to "MBC 1",
        "MBC.4.ae" to "MBC 4",
        "Alkass.One.HD.ae" to "Alkass One HD",
        "beIN.Sports.HD.ae" to "beIN Sports HD"
    )

    private val beinFeed = mapOf(
        "beIN_SPORTS1_DIGITAL_Mono_AR.bein" to "beIN_SPORTS1_DIGITAL_Mono_AR",
        "beIN_SPORTS6_DIGITAL_Mono-d-1_AR.bein" to "beIN_SPORTS6_DIGITAL_Mono-d-1_AR",
        "beIN_SPORTS_MAX6_DIGITAL_Mono_EN.bein" to "beIN_SPORTS_MAX6_DIGITAL_Mono_EN",
        "Alkass_1_AR.bein" to "Alkass_1_AR"
    )

    private val feed = aeFeed + beinFeed

    private fun id(channelName: String, names: Map<String, String> = feed) =
        EpgMatch.best(channelName, names)?.first

    // ------------------------------------------------- the user's real channels

    @Test fun alEmaratMatches() = assertEquals("Emarat.HD.ae", id("AR: Al Emarat TV 4K ◉"))

    @Test fun abuDhabiTvMatches() = assertEquals("Abu.Dhabi.HD.ae", id("AR: Abu Dhabi TV 4K ◉"))

    @Test fun nationalGeoMatchesByTokensNotOrder() =
        assertEquals("Nat.Geo.Abu.Dhabi.HD.ae", id("AR: Abu Dhabi National Geo 4K"))

    @Test fun dubaiTvMatchesPlainDubai() = assertEquals("Dubai.ae", id("AR: Dubai TV 4K ◉"))

    @Test fun samaDubaiMatchesItsOwnChannelNotDubai() =
        assertEquals("Sama.Dubai.ae", id("AR: Sama Dubai 4K"))

    @Test fun mbcChannelsKeepTheirNumber() {
        assertEquals("MBC.1.ae", id("AR: MBC 1 4K ◉"))
        assertEquals("MBC.4.ae", id("AR: MBC 4 4K ◉"))
    }

    /** The emoji stands in for the "O": SP⚽RTS must still read as "sports". */
    @Test fun beinSportsOneMatchesDespiteTheFootballAndModifierLetters() =
        assertEquals("beIN_SPORTS1_DIGITAL_Mono_AR.bein", id("8K: beIN SP⚽RTS 1 ᴴᴰ ◉"))

    /** SPORTS6 exists beside SPORTS_MAX6; the six must not drift to MAX6. */
    @Test fun beinSportsSixPrefersSportsSixOverMaxSix() =
        assertEquals("beIN_SPORTS6_DIGITAL_Mono-d-1_AR.bein", id("8K: beIN SP⚽RTS 6 ᴴᴰ ◉"))

    @Test fun alkassNumbersMatchIncludingWordNumbers() {
        // "ALKASS 1" reaches "Alkass_1_AR"; "Alkass One" alone also resolves.
        assertEquals("Alkass_1_AR.bein", id("F: ALKASS 1 ᴴᴰ"))
        assertNotNull(EpgMatch.best("Alkass One HD", mapOf("Alkass.One.HD.ae" to "Alkass One HD")))
    }

    @Test fun sportsChannelDoesNotFallBackToTheGeneralChannel() {
        // "Abu Dhabi Sport TV" must reach the sports feed, never "Abu Dhabi HD".
        assertEquals("en:.Abu.Dhabi.Sports.HDR.ae", id("SPO: Abu Dhabi Sport TV 4K"))
        assertEquals("Dubai.Sports.1.ae", id("SPO: Dubai Sport 1 4K"))
    }

    @Test fun sharjahTvMatchesNothingInThisFeed() =
        assertNull(id("AR: Sharjah TV 4K"))

    // ----------------------------------------------------------------- guards

    /** Numbers alone are not identity: "One TV" must never absorb beIN SPORTS 1. */
    @Test fun aSharedNumberAloneNeverMatches() {
        assertNull(EpgMatch.best("8K: beIN SPORTS 1 ᴴᴰ", mapOf("One.TV.ae" to "One TV")))
    }

    /** Containment must not absorb a longer name: Sport TV is not Abu Dhabi HD. */
    @Test fun aLongerNameIsNotAbsorbedByAShorterOne() {
        assertNull(
            EpgMatch.best(
                "SPO: Abu Dhabi Sport TV 4K",
                mapOf("Abu.Dhabi.HD.ae" to "Abu Dhabi HD")
            )
        )
    }

    // ------------------------------------------------------------- normalize

    @Test fun normalizeDropsQualityTokensPrefixAndTv() {
        assertEquals("abu dhabi", EpgMatch.normalize("AR: Abu Dhabi TV 4K ◉"))
    }

    @Test fun normalizeDropsTheArticleOnlyAtTheFront() {
        assertEquals("emarat", EpgMatch.normalize("Al Emarat"))
        assertEquals("dafrah", EpgMatch.normalize("Al Dafrah"))
    }

    @Test fun normalizeFoldsModifierLettersAndSymbolsInsideWords() {
        assertEquals("sky news", EpgMatch.normalize("AR: Sky News 4K"))
        assertEquals("bein sprts 1", EpgMatch.normalize("8K: beIN SP⚽RTS 1 ᴴᴰ ◉"))
    }

    @Test fun normalizeFoldsNumbersAndPlurals() {
        assertEquals("dubai sports 1", EpgMatch.normalize("Dubai Sports 1"))
        assertEquals("alkass 1", EpgMatch.normalize("Alkass One HD"))
    }

    @Test fun fillerOnlyNameHasNoTokens() {
        assertTrue(EpgMatch.tokens("HD 4K TV").isEmpty())
    }

    // ---------------------------------------------------------------- scoring

    @Test fun equalSetsScoreOne() {
        assertEquals(1.0, EpgMatch.score(setOf("dubai"), setOf("dubai")), 0.0001)
    }

    @Test fun extraNumericTokenKeepsAContainmentScore() {
        assertTrue(EpgMatch.score(setOf("dubai", "sport"), setOf("dubai", "sport", "1")) > 0.8)
    }

    @Test fun anExtraWordDropsTheScoreToJaccard() {
        val s = EpgMatch.score(setOf("abu", "dhabi", "sport"), setOf("abu", "dhabi"))
        assertEquals(2.0 / 3.0, s, 0.0001)
    }

    @Test fun emptySetScoresZero() {
        assertEquals(0.0, EpgMatch.score(emptySet(), setOf("dubai")), 0.0001)
    }

    // ------------------------------------------------------------------- best

    @Test fun tiesPreferShorterNameThenSmallerId() {
        val names = mapOf("z" to "Dubai", "a" to "Dubai HD")
        assertEquals("z", EpgMatch.best("Dubai", names)?.first)
    }

    @Test fun emptyGuideResolvesToNull() {
        assertNull(EpgMatch.best("Dubai", emptyMap()))
    }

    // ------------------------------------------------------------- parser

    @Test fun parseStreamCapturesTheFirstDisplayNamePerChannel() {
        val xml = """
            <tv>
              <channel id="a"><display-name>A First</display-name><display-name>A Second</display-name></channel>
              <channel id="b"><display-name>B Only</display-name></channel>
              <programme start="20261215100000 +0000" stop="20261215110000 +0000" channel="a">
                <title>Show</title>
              </programme>
            </tv>
        """.trimIndent()
        val names = LinkedHashMap<String, String>()
        val programmes = EpgParser.parseStream(ByteArrayInputStream(xml.toByteArray()), names)
        assertNotNull(programmes["a"])
        assertEquals("A First", names["a"])
        assertEquals("B Only", names["b"])
    }
}
