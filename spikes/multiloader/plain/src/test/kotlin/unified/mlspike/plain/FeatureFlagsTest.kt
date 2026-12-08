package unified.mlspike.plain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FeatureFlagsTest {
    @Test
    fun defaultsParse() {
        val flags = FeatureFlags.parse(FeatureFlags.DEFAULTS)
        assertTrue(flags.flag("title_hook", false))
        assertEquals("default", flags.text("label", "?"))
    }

    @Test
    fun malformedAndInvalidValuesFallBack() {
        val flags = FeatureFlags.parse("=x\nnoequals\n # c\ntitle_hook=yes\nlabel = a=b \n")
        assertFalse(flags.flag("title_hook", false))
        assertEquals("a=b", flags.text("label", "?"))
        assertEquals(setOf("title_hook", "label"), flags.keys())
    }
}
