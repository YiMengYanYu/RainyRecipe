package top.rainydrm.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeParserTest {
    @Test
    fun `parses canonical shaped structure`() {
        val parsed = RecipeParser.parseShaped("{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}")
        assertEquals(
            listOf(
                listOf("皮革", "下界合金锭", "皮革"),
                listOf("幻翼膜", "", "幻翼膜"),
                listOf("幻翼膜", "", "幻翼膜"),
            ),
            parsed.rows,
        )
        assertEquals(parsed.rows, parsed.trimmedOrNull())
    }

    @Test
    fun `ignores spaces and accepts full width punctuation`() {
        val parsed = RecipeParser.parseShaped(
            "｛ 【 皮革 ， 下界合金锭 ， 皮革 】 ， 【 幻翼膜 ， ， 幻翼膜 】 ， 【 幻翼膜 ， ， 幻翼膜 】 ｝"
        )
        assertEquals("皮革", parsed.rows[0][0])
        assertEquals("", parsed.rows[1][1])
        assertEquals("幻翼膜", parsed.rows[2][2])
    }

    @Test
    fun `trims outer empty rows and columns to two by two`() {
        val parsed = RecipeParser.parseShaped("{[,,],[白桦木板,白桦木板,],[白桦木板,白桦木板,]} ")
        assertEquals(
            listOf(
                listOf("白桦木板", "白桦木板"),
                listOf("白桦木板", "白桦木板"),
            ),
            parsed.trimmedOrNull(),
        )
    }

    @Test
    fun `rejects all empty structure`() {
        val parsed = RecipeParser.parseShaped("{[,,],[,,],[,,]}")
        assertTrue(parsed.isEmpty)
        assertNull(parsed.trimmedOrNull())
    }

    @Test
    fun `reports missing row`() {
        val error = assertFailsWith<RecipeParseException> {
            RecipeParser.parseShaped("{[钻石,钻石,钻石],[钻石,钻石,钻石]}")
        }
        assertTrue(error.message!!.contains("缺少第 3 行"), error.message)
    }

    @Test
    fun `reports extra fourth row`() {
        val error = assertFailsWith<RecipeParseException> {
            RecipeParser.parseShaped("{[钻石,钻石,钻石],[钻石,钻石,钻石],[钻石,钻石,钻石],[钻石,钻石,钻石]}")
        }
        assertTrue(error.message!!.contains("第 4 行多余"), error.message)
    }

    @Test
    fun `reports row and cell for missing cell`() {
        val error = assertFailsWith<RecipeParseException> {
            RecipeParser.parseShaped("{[钻石,钻石,钻石],[钻石,钻石],[钻石,钻石,钻石]}")
        }
        assertTrue(error.message!!.contains("第 2 行"), error.message)
        assertTrue(error.message!!.contains("第 3 格"), error.message)
    }

    @Test
    fun `reports extra cell in a row`() {
        val error = assertFailsWith<RecipeParseException> {
            RecipeParser.parseShaped("{[钻石,钻石,钻石,钻石],[钻石,钻石,钻石],[钻石,钻石,钻石]}")
        }
        assertTrue(error.message!!.contains("第 1 行第 4 格"), error.message)
    }

    @Test
    fun `reports missing closing bracket and brace and nested braces`() {
        assertTrue(
            assertFailsWith<RecipeParseException> {
                RecipeParser.parseShaped("{[钻石,钻石,钻石],[钻石,钻石,钻石],[钻石,钻石,钻石]")
            }.message!!.contains("右花括号")
        )
        assertTrue(
            assertFailsWith<RecipeParseException> {
                RecipeParser.parseShaped("{[钻石,钻石,钻石],[钻石,钻石,钻石],[钻石,钻石,钻石}")
            }.message!!.contains("右方括号")
        )
        assertTrue(
            assertFailsWith<RecipeParseException> {
                RecipeParser.parseShaped("{[{钻石},,],[,,],[,,]}")
            }.message!!.contains("非法括号")
        )
    }

    @Test
    fun `parses shapeless one to nine ingredients and rejects bad counts`() {
        assertEquals(listOf("白桦木板"), RecipeParser.parseShapeless("{白桦木板}"))
        val nine = (1..9).map { "物品$it" }
        assertEquals(nine, RecipeParser.parseShapeless("{" + nine.joinToString(",") + "}"))
        assertEquals(listOf("钻石", "煤炭"), RecipeParser.parseShapeless("｛ 钻石 ， 煤炭 ｝"))
        assertTrue(
            assertFailsWith<RecipeParseException> {
                RecipeParser.parseShapeless("{" + (1..10).joinToString(",") { "物品$it" } + "}")
            }.message!!.contains("最多只能有 9 个")
        )
    }

    @Test
    fun `rejects empty shapeless cells and brackets`() {
        assertTrue(
            assertFailsWith<RecipeParseException> { RecipeParser.parseShapeless("{钻石,,煤炭}") }
                .message!!.contains("第 2 个原料为空")
        )
        assertTrue(
            assertFailsWith<RecipeParseException> { RecipeParser.parseShapeless("{[钻石,煤炭]}") }
                .message!!.contains("方括号")
        )
        assertTrue(
            assertFailsWith<RecipeParseException> { RecipeParser.parseShapeless("{}") }
                .message!!.contains("至少需要 1 个原料")
        )
    }
}
