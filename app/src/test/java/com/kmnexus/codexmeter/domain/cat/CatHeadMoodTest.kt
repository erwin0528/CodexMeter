package com.kmnexus.codexmeter.domain.cat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatHeadMoodTest {
    @Test
    fun `cat head follows how full the bowl is`() {
        assertNull(CatHeadMood.fromRemaining(null))
        assertEquals(CatHeadMood.Sleepy, CatHeadMood.fromRemaining(0))
        assertEquals(CatHeadMood.Content, CatHeadMood.fromRemaining(1))
        assertEquals(CatHeadMood.Content, CatHeadMood.fromRemaining(59))
        assertEquals(CatHeadMood.Hungry, CatHeadMood.fromRemaining(60))
        assertEquals(CatHeadMood.Hungry, CatHeadMood.fromRemaining(100))
    }
}
