package top.rainydrm.lang

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class NameResolverTest {
    private val valid = setOf("diamond", "granite", "stone", "iron_chain", "chain", "music_disc_11", "music_disc_13", "music_disc_cat")

    private fun resolver(
        custom: Map<String, List<String>> = emptyMap(),
        builtin: Map<String, List<String>> = emptyMap(),
        official: Map<String, List<String>> = emptyMap(),
    ) = NameResolver(custom, builtin, official, valid)

    @Test
    fun `lookup order is custom then builtin then official then english id`() {
        val resolver = resolver(
            custom = mapOf("石头" to listOf("granite")),
            builtin = mapOf("石头" to listOf("stone"), "唱片" to listOf("music_disc_11")),
            official = mapOf(
                "石头" to listOf("stone"),
                "钻石" to listOf("diamond"),
                "唱片" to listOf("music_disc_13", "music_disc_11"),
            ),
        )
        assertEquals(NameResolution.Found("granite"), resolver.resolve("石头"))
        assertEquals(NameResolution.Found("diamond"), resolver.resolve("钻石"))
        assertEquals(NameResolution.Found("music_disc_11"), resolver.resolve("唱片"))
        assertEquals(NameResolution.Found("diamond"), resolver.resolve("DIAMOND"))
        assertEquals(NameResolution.Found("diamond"), resolver.resolve(" minecraft:diamond "))
        assertEquals(NameResolution.Found("diamond"), resolver.resolve("钻石"))
    }

    @Test
    fun `official duplicate names report candidates instead of picking one`() {
        val resolver = resolver(
            official = mapOf("音乐唱片" to listOf("music_disc_13", "music_disc_11", "music_disc_13")),
        )
        val result = assertIs<NameResolution.Ambiguous>(resolver.resolve("音乐唱片"))
        assertEquals(listOf("music_disc_11", "music_disc_13"), result.candidates)
    }

    @Test
    fun `renamed alias target picks the id available on this server`() {
        val onlyChain = NameResolver(
            emptyMap(),
            mapOf("锁链" to listOf("iron_chain", "chain")),
            emptyMap(),
            valid - "iron_chain",
        )
        assertEquals(NameResolution.Found("chain"), onlyChain.resolve("锁链"))
        val onlyIron = NameResolver(
            emptyMap(),
            mapOf("锁链" to listOf("iron_chain", "chain")),
            emptyMap(),
            setOf("iron_chain"),
        )
        assertEquals(NameResolution.Found("iron_chain"), onlyIron.resolve("锁链"))
    }

    @Test
    fun `targets not valid on this server are skipped and unknown names fail`() {
        val resolver = resolver(builtin = mapOf("不存在物品" to listOf("not_an_item", "diamond")))
        assertEquals(NameResolution.Found("diamond"), resolver.resolve("不存在物品"))
        assertIs<NameResolution.NotFound>(resolver.resolve("not_an_item"))
        assertIs<NameResolution.NotFound>(resolver.resolve(""))
    }
}
