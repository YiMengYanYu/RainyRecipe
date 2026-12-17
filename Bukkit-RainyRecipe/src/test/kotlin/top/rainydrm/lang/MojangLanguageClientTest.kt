package top.rainydrm.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MojangLanguageClientTest {
    @Test
    fun `parses only item and block translation keys with string values`() {
        val json = """
            {
              "item.minecraft.diamond": "钻石",
              "block.minecraft.stone": "石头",
              "item.minecraft.elytra": "鞘翅",
              "item.minecraft.number": 123,
              "gui.done": "完成",
              "block.minecraft.air": "空气"
            }
        """.trimIndent()
        val data = MojangLanguageClient.parseLanguageJson(json.toByteArray(Charsets.UTF_8))
        assertEquals(
            mapOf(
                "item.minecraft.diamond" to "钻石",
                "block.minecraft.stone" to "石头",
                "item.minecraft.elytra" to "鞘翅",
                "block.minecraft.air" to "空气",
            ),
            data.translations,
        )
    }

    @Test
    fun `rejects invalid json and files with no item translations`() {
        val invalid = assertFailsWith<LanguageException> {
            MojangLanguageClient.parseLanguageJson("not json".toByteArray())
        }
        assertTrue(invalid.message!!.contains("JSON"))
        val empty = assertFailsWith<LanguageException> {
            MojangLanguageClient.parseLanguageJson("""{"gui.done":"完成"}""".toByteArray())
        }
        assertTrue(empty.message!!.contains("没有任何物品译名"))
    }
}
