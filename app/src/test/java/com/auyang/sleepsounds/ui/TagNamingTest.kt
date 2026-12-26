package com.auyang.sleepsounds.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagNamingTest {
    @Test
    fun `default tag name uses the smallest unused number`() {
        assertEquals("标签2", TagNaming.nextDefault(listOf("标签1", "标签3")))
        assertEquals("标签1", TagNaming.nextDefault(listOf("呼噜")))
        assertEquals("标签4", TagNaming.nextDefault(listOf("标签1", "标签2", "标签3")))
    }

    @Test
    fun `custom tag name is trimmed and blank is rejected`() {
        assertEquals("深呼吸", TagNaming.clean("  深呼吸  "))
        assertNull(TagNaming.clean("   "))
    }
}
