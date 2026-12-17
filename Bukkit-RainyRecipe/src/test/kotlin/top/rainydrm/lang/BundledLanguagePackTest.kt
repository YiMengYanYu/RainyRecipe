package top.rainydrm.lang

import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BundledLanguagePackTest {
    @Test
    fun `selects base and applies only deltas up to the server version`() {
        val pack = BundledLanguagePack(
            baseVersion = "1.20.1",
            versions = listOf("1.20.1", "1.20.5", "1.21"),
            base = mapOf("item.minecraft.a" to "A", "item.minecraft.removed" to "旧"),
            overrides = mapOf(
                "1.20.5" to mapOf(
                    "item.minecraft.a" to "A2",
                    "item.minecraft.added" to "新增",
                    "item.minecraft.removed" to null,
                ),
                "1.21" to mapOf("item.minecraft.added" to "新增3"),
            ),
        )
        assertEquals(mapOf("item.minecraft.a" to "A", "item.minecraft.removed" to "旧"), pack.translationsFor("1.20.1"))
        assertEquals(pack.translationsFor("1.20.1"), pack.translationsFor("1.20.4"))
        assertEquals("A2", pack.translationsFor("1.20.5")["item.minecraft.a"])
        assertEquals("新增", pack.translationsFor("1.20.5")["item.minecraft.added"])
        assertFalse("item.minecraft.removed" in pack.translationsFor("1.20.5"))
        assertEquals("新增3", pack.translationsFor("1.21")["item.minecraft.added"])
        // 比包内最新标记还新的服务端沿用最新标记，新物品靠英文 ID/别名兜底。
        assertEquals(pack.translationsFor("1.21"), pack.translationsFor("26.4"))
        // 低于基础版本时使用基础版本，而不是空表。
        assertEquals(pack.translationsFor("1.20.1"), pack.translationsFor("1.19.4"))
    }

    @Test
    fun `compares dotted numeric versions`() {
        assertTrue(BundledLanguagePack.compareVersions("1.20.1", "1.20.2") < 0)
        assertTrue(BundledLanguagePack.compareVersions("1.21.11", "26.1") < 0)
        assertEquals(0, BundledLanguagePack.compareVersions("26.1", "26.1.0"))
    }

    @Test
    fun `bundled resource contains all release markers and resolves names offline`() {
        val stream = javaClass.classLoader.getResourceAsStream(LanguageBundleCodec.RESOURCE)
            ?: error("bundled language resource missing")
        val pack = stream.use { LanguageBundleCodec.loadBundled(it) }
        assertTrue(pack.versions.size >= 24, "versions=${pack.versions}")
        assertTrue("1.20.1" in pack.versions)
        assertTrue("26.4" in pack.versions)
        assertEquals("1.20.1", pack.baseVersion)
        assertTrue(pack.base.size >= 2000)

        val translations = pack.translationsFor("1.20.1")
        assertEquals("鞘翅", translations["item.minecraft.elytra"])
        assertEquals("钻石", translations["item.minecraft.diamond"])
        assertEquals("下界合金锭", translations["item.minecraft.netherite_ingot"])
        assertEquals("幻翼膜", translations["item.minecraft.phantom_membrane"])
        assertEquals("白桦木板", translations["block.minecraft.birch_planks"])
        assertEquals("木棍", translations["item.minecraft.stick"])
        assertEquals("工作台", translations["block.minecraft.crafting_table"])
        assertEquals("皮革", translations["item.minecraft.leather"])

        // 不联网，只用内置语言包和内置别名资源，确认这组配方名称都能解析。
        val catalog = MaterialCatalog(Logger.getLogger("BundledLanguagePackTest"))
        catalog.applyLanguage(translations)
        assertEquals(NameResolution.Found("elytra"), catalog.resolve("鞘翅"))
        assertEquals(NameResolution.Found("netherite_ingot"), catalog.resolve("下界合金锭"))
        assertEquals(NameResolution.Found("phantom_membrane"), catalog.resolve("幻翼膜"))
        assertEquals(NameResolution.Found("birch_planks"), catalog.resolve("白桦木板"))
        assertEquals(NameResolution.Found("crafting_table"), catalog.resolve("工作台"))
        assertEquals(NameResolution.Found("stick"), catalog.resolve("木棍"))
        assertEquals(NameResolution.Found("leather"), catalog.resolve("皮革"))
        assertEquals(NameResolution.Found("diamond"), catalog.resolve("钻石"))
        assertEquals(NameResolution.Found("music_disc_11"), catalog.resolve("C418-11"))
        assertEquals(
            NameResolution.Found("silence_armor_trim_smithing_template"),
            catalog.resolve("幽静盔甲纹饰"),
        )
        val ambiguous = assertIs<NameResolution.Ambiguous>(catalog.resolve("音乐唱片"))
        assertTrue(ambiguous.candidates.contains("music_disc_11"))
    }

    @Test
    fun `manual zh_cn parser keeps only item and block string keys`() {
        val json = """
            {
              "item.minecraft.diamond": "钻石",
              "block.minecraft.stone": "石头",
              "item.minecraft.number": 123,
              "gui.done": "完成"
            }
        """.trimIndent()
        assertEquals(
            mapOf("item.minecraft.diamond" to "钻石", "block.minecraft.stone" to "石头"),
            LanguageBundleCodec.parseManualJson(json.toByteArray(Charsets.UTF_8)),
        )
    }
}
