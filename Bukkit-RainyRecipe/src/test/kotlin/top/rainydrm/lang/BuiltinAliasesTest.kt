package top.rainydrm.lang

import org.bukkit.Material
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BuiltinAliasesTest {
    private val validIds: Set<String> = Material.values()
        .filter { it != Material.AIR && it.isItem }
        .map { it.name.lowercase(Locale.ROOT) }
        .toSet()

    private val aliases: Map<String, List<String>> = run {
        val stream = javaClass.classLoader.getResourceAsStream("aliases_zh.yml")
            ?: error("aliases_zh.yml resource missing")
        stream.use { input ->
            val result = AliasLoader.load(InputStreamReader(input, StandardCharsets.UTF_8))
            assertTrue(result.problems.isEmpty(), result.problems.toString())
            result.aliases
        }
    }

    @Test
    fun `contains only the small set of legacy names that official names do not cover`() {
        assertEquals(58, aliases.size)
        assertEquals(listOf("turtle_scute", "scute"), aliases["鳞甲"])
        assertEquals(listOf("iron_chain", "chain"), aliases["锁链"])
    }

    @Test
    fun `every builtin alias resolves to a valid item on 1_20_1`() {
        val resolver = NameResolver(emptyMap(), aliases, emptyMap(), validIds)
        for (name in aliases.keys) {
            val result = resolver.resolve(name)
            assertIs<NameResolution.Found>(result, "旧中文名 [$name] 在 1.20.1 API 中不可用：$result")
            assertTrue(result.materialId in validIds)
        }
    }

    @Test
    fun `difficult legacy names are distinguished by aliases rather than ambiguous official names`() {
        val resolver = NameResolver(emptyMap(), aliases, emptyMap(), validIds)
        assertEquals(NameResolution.Found("music_disc_11"), resolver.resolve("C418-11"))
        assertEquals(NameResolution.Found("creeper_banner_pattern"), resolver.resolve("苦力怕盾徽"))
        assertEquals(NameResolution.Found("silence_armor_trim_smithing_template"), resolver.resolve("幽静盔甲纹饰"))
        assertEquals(NameResolution.Found("waxed_copper_block"), resolver.resolve("涂蜡铜块"))
        assertEquals(NameResolution.Found("clay"), resolver.resolve("黏土块"))
        assertEquals(NameResolution.Found("scute"), resolver.resolve("鳞甲"))
    }
}
