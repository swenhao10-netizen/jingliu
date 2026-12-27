package com.novi.cleanfeed

import com.novi.cleanfeed.bili.BQuality
import com.novi.cleanfeed.bili.BiliPlayer
import com.novi.cleanfeed.daily.Daily
import com.novi.cleanfeed.rules.Rules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenBugsTest {
    @Test fun regexWithGFlagIgnoresCase() {
        assertTrue(Rules.ruleRegex("/加v/g")!!.containsMatchIn("加V领资料"))
    }

    @Test fun mp4QualityListStopsAt1080p() {
        val qs = listOf(BQuality(120, "4K"), BQuality(112, "1080P+"), BQuality(80, "1080P"), BQuality(64, "720P"))
        assertEquals(listOf(80, 64), BiliPlayer.mp4Qualities(qs).map { it.qn })
    }

    @Test fun allDismissedTodayStaysEmpty() {
        assertEquals(Daily.Cache.SAVED, Daily.cacheState(savedDay = "2026-12-27", today = "2026-12-27"))
        assertEquals(Daily.Cache.BUILD, Daily.cacheState(savedDay = "2026-12-26", today = "2026-12-27"))
    }
}
