package top.rainydrm.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeKeysTest {
    @Test
    fun `lowercases input and allows lowercase letters digits underscore hyphen`() {
        assertEquals("qiaochi_1-a", RecipeKeys.requireValid(" Qiaochi_1-A "))
        assertEquals("abc", RecipeKeys.normalizeOrNull("ABC"))
    }

    @Test
    fun `rejects dots slashes spaces and chinese`() {
        for (bad in listOf("a.b", "a/b", "a b", "配方", "", "-")) {
            if (bad == "-") {
                // hyphen is allowed, this guards against accidental trim changes
                assertEquals("-", RecipeKeys.requireValid(bad))
                continue
            }
            assertNull(RecipeKeys.normalizeOrNull(bad), bad)
            assertTrue(assertFailsWith<RecipeException> { RecipeKeys.requireValid(bad) }.message!!.contains("配方名称"))
        }
    }
}
