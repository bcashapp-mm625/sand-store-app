package com.sandstore.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageNamesTest {
    private val arabic = Regex("[\\u0600-\\u06FF]")

    @Test fun knownStagesHaveArabicNames() {
        for (s in listOf("new","payment_review","confirmed","ready","shipped","out_for_delivery","delivered","cancelled","refused")) {
            assertTrue("stage $s", arabic.containsMatchIn(StageNames.of(s)))
        }
    }
    @Test fun unknownStagePassesThrough() {
        assertEquals("some_future_stage", StageNames.of("some_future_stage"))
    }
    @Test fun wordingMatchesStoreSite() {
        assertEquals("جاري التجهيز", StageNames.of("confirmed"))
        assertEquals("تم التسليم", StageNames.of("delivered"))
        assertEquals("خرج للتوصيل", StageNames.of("out_for_delivery"))
    }
}
