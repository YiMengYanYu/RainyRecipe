package top.rainydrm.lang

import kotlin.test.Test
import kotlin.test.assertEquals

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
}
