package top.rainydrm.lang

import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LanguageServiceTest {
    @Test
    fun `extracts minecraft version from bukkit version strings`() {
        assertEquals("1.20.1", LanguageService.extractMinecraftVersion("1.20.1-R0.1-SNAPSHOT"))
        assertEquals("1.21.11", LanguageService.extractMinecraftVersion("1.21.11-R0.1-SNAPSHOT"))
        assertEquals("26.1", LanguageService.extractMinecraftVersion("26.1-R0.1-SNAPSHOT"))
        assertEquals("26.1.1", LanguageService.extractMinecraftVersion("26.1.1.build.29-R0.1-SNAPSHOT"))
        assertEquals("26.1.2", LanguageService.extractMinecraftVersion("26.1.2.build.74"))
        assertEquals("26.4", LanguageService.extractMinecraftVersion("26.4.build.71-R0.1-SNAPSHOT"))
    }

    @Test
    fun `loads bundled offline data and lets manual zh_cn override it`(@TempDir dir: File) {
        val logger = Logger.getLogger("LanguageServiceTest")
        val service = LanguageService(logger, dir)
        val first = assertIs<LanguageLoadResult.Success>(service.load("1.20.1-R0.1-SNAPSHOT"))
        assertEquals("1.20.1", first.selectedVersion)
        assertEquals("鞘翅", first.data.translations["item.minecraft.elytra"])
        assertTrue(first.origin.contains("内置合并语言包"))
        assertTrue(!first.origin.contains("手动"))

        File(dir, "zh_cn.json").writeText(
            """{"item.minecraft.diamond":"测试钻石","item.minecraft.elytra":"测试鞘翅"}""",
            Charsets.UTF_8,
        )
        val overridden = assertIs<LanguageLoadResult.Success>(
            service.load("26.1.1.build.29-R0.1-SNAPSHOT")
        )
        assertEquals("26.1.1", overridden.selectedVersion)
        assertEquals("测试钻石", overridden.data.translations["item.minecraft.diamond"])
        assertEquals("测试鞘翅", overridden.data.translations["item.minecraft.elytra"])
        // 手动文件只覆盖给出的键，其余名称仍来自内置包。
        assertEquals("工作台", overridden.data.translations["block.minecraft.crafting_table"])
        assertTrue(overridden.origin.contains("手动 zh_cn.json"))
    }
}
