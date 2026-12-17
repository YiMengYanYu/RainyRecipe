package top.rainydrm.command

import top.rainydrm.util.RecipeException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommandInputParserTest {
    @Test
    fun `keeps original add syntax working`() {
        val request = CommandInputParser.parseAdd(
            listOf(
                "qiaochi",
                "{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}",
                "鞘翅",
            )
        )
        assertEquals("qiaochi", request.name)
        assertEquals("鞘翅", request.product)
        assertNull(request.amount)
        assertEquals(
            "{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}",
            request.structure,
        )
    }

    @Test
    fun `accepts arbitrary spaces inside structure and optional amount`() {
        val tokens = "add demo { [皮革, 下界合金锭, 皮革], [幻翼膜, , 幻翼膜], [幻翼膜, , 幻翼膜] } 鞘翅 2"
            .split(" ").drop(1)
        val request = CommandInputParser.parseAdd(tokens)
        assertEquals("demo", request.name)
        assertEquals("鞘翅", request.product)
        assertEquals(2, request.amount)
        assertTrue(request.structure.contains(" "))
        assertTrue(request.structure.startsWith("{"))
        assertTrue(request.structure.endsWith("}"))
    }

    @Test
    fun `accepts full width punctuation, uppercase name and product with spaces`() {
        val request = CommandInputParser.parseAdd(
            listOf("My_Recipe", "｛【皮革，下界合金锭，皮革】，【幻翼膜，，幻翼膜】，【幻翼膜，，幻翼膜】｝", "鞘翅")
        )
        assertEquals("my_recipe", request.name)
        assertEquals("鞘翅", request.product)
        assertEquals("{[皮革，下界合金锭，皮革],[幻翼膜，，幻翼膜],[幻翼膜，，幻翼膜]}".replace('，', ','), request.structure)

        val spacedProduct = CommandInputParser.parseAdd(listOf("x", "{[钻石,,],[,,],[,,]}", "铁", "剑"))
        assertEquals("铁 剑", spacedProduct.product)
        val oldDiscName = CommandInputParser.parseAdd(listOf("disc", "{[钻石,,],[,,],[,,]}", "C418-11"))
        assertEquals("C418-11", oldDiscName.product)
        assertNull(oldDiscName.amount)
        val discWithAmount = CommandInputParser.parseAdd(listOf("disc", "{[钻石,,],[,,],[,,]}", "C418-11", "2"))
        assertEquals("C418-11", discWithAmount.product)
        assertEquals(2, discWithAmount.amount)
    }

    @Test
    fun `reports useful errors for malformed add commands`() {
        assertTrue(
            assertFailsWith<RecipeException> {
                CommandInputParser.parseAdd(listOf("name", "{[钻石,,],[,,],[,,]}"))
            }.message!!.contains("缺少产物")
        )
        // 末尾不是整数的多余词会作为产物名称的一部分，交给名称解析报“物品不存在”。
        val extraWord = CommandInputParser.parseAdd(listOf("name", "{[钻石,,],[,,],[,,]}", "钻石", "abc"))
        assertEquals("钻石 abc", extraWord.product)
        assertNull(extraWord.amount)
        assertTrue(
            assertFailsWith<RecipeException> {
                CommandInputParser.parseAdd(listOf("name", "{[钻石,,],[,,],[,,]", "钻石"))
            }.message!!.contains("右花括号")
        )
        assertTrue(
            assertFailsWith<RecipeException> {
                CommandInputParser.parseAdd(listOf("name", "junk", "{[钻石,,],[,,],[,,]}", "钻石"))
            }.message!!.contains("多余内容")
        )
        val negative = CommandInputParser.parseAdd(listOf("name", "{[钻石,,],[,,],[,,]}", "钻石", "-1"))
        assertEquals(-1, negative.amount)
    }
}
