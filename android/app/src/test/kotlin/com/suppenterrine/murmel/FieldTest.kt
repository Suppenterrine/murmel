package com.suppenterrine.murmel

import android.text.InputType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldTest {
    @Test
    fun `Knopf nur in Textfeldern und nie bei Passwoertern`() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(isDictatable(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        assertTrue(isDictatable(text or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE))
        assertFalse(isDictatable(InputType.TYPE_NULL))
        assertFalse(isDictatable(InputType.TYPE_CLASS_NUMBER))
        // Niagara Launcher, Homescreen
        assertFalse(isDictatable(2_621_617))
        assertFalse(isDictatable(text or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertFalse(isDictatable(text or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertFalse(isDictatable(text or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
    }
}
