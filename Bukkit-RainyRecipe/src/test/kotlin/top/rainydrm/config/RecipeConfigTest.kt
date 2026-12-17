package top.rainydrm.config

import org.junit.jupiter.api.io.TempDir
import top.rainydrm.model.IngredientSlot
import top.rainydrm.model.RecipeDefinition
import top.rainydrm.model.RecipeLayout
import top.rainydrm.model.RecipeType
import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecipeConfigTest {
    private val logger = Logger.getLogger("RainyRecipeConfigTest")

    private fun sample(name: String = "demo"): RecipeDefinition {
        val grid = listOf(
            listOf(IngredientSlot("diamond", "钻石"), IngredientSlot(null, ""), IngredientSlot("diamond", "钻石")),
            listOf(IngredientSlot(null, ""), IngredientSlot(null, ""), IngredientSlot(null, "")),
            listOf(IngredientSlot("diamond", "钻石"), IngredientSlot(null, ""), IngredientSlot("diamond", "钻石")),
        )
        return RecipeDefinition(
            name = name,
            type = RecipeType.SHAPED,
            rawStructure = "{[钻石,,钻石],[,,],[钻石,,钻石]}",
            rawProduct = "钻石",
            productId = "diamond",
            amount = 2,
            layout = RecipeLayout.Shaped(grid),
        )
    }

    @Test
    fun `set recipe uses the same file and survives reload`(@TempDir dir: File) {
        val config = RecipeConfig(File(dir, "RainyRecipe"), logger)
        assertNull(config.load())
        assertTrue(config.setRecipe(sample()))
        assertTrue(File(dir, "RainyRecipe/recipe.yml").isFile)

        val reloaded = RecipeConfig(File(dir, "RainyRecipe"), logger)
        assertNull(reloaded.load())
        val entry = reloaded.readEntries().entries.single()
        assertEquals("demo", entry.name)
        assertEquals("钻石", entry.rawProduct)
        assertEquals("diamond", entry.itemId)
        assertEquals(2, entry.amount)
        assertEquals(listOf("diamond", "", "diamond", "", "", "", "diamond", "", "diamond"), entry.ingredientIds)
    }

    @Test
    fun `legacy entries load individually and bad or dotted entries are reported without deletion`(@TempDir dir: File) {
        val folder = File(dir, "RainyRecipe")
        folder.mkdirs()
        val yaml = """
            recipes:
              good:
                recipe: '{[石头,,],[,,],[,,]}'
                item: 钻石
              Broken:
                recipe: '{[石头,,],[,,],[,,]}'
              dotted:
                nested:
                  recipe: '{[石头,,],[,,],[,,]}'
                  item: 钻石
        """.trimIndent()
        File(folder, "recipe.yml").writeText(yaml, Charsets.UTF_8)
        val config = RecipeConfig(folder, logger)
        assertNull(config.load())
        val result = config.readEntries()
        assertEquals(listOf("good"), result.entries.map { it.name })
        val good = result.entries.single()
        assertFalse(good.isFullyResolved)
        assertEquals("钻石", good.rawProduct)
        assertTrue(result.problems.any { it.name == "Broken" && it.reason.contains("缺少产物") })
        assertTrue(result.problems.any { it.name == "dotted.nested" && it.reason.contains("点号") })
        // 再读一次仍然能读到坏条目，证明没有删除用户配置
        val again = RecipeConfig(folder, logger)
        assertNull(again.load())
        assertTrue(again.readEntries().problems.any { it.name == "Broken" })
    }

    @Test
    fun `backfill adds english ids while preserving chinese fields and migrates uppercase key`(@TempDir dir: File) {
        val folder = File(dir, "RainyRecipe")
        folder.mkdirs()
        File(folder, "recipe.yml").writeText(
            """
            recipes:
              Demo:
                recipe: '{[钻石,,钻石],[,,],[钻石,,钻石]}'
                item: 钻石
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val config = RecipeConfig(folder, logger)
        assertNull(config.load())
        val entry = config.readEntries().entries.single()
        assertEquals("demo", entry.name)
        assertEquals("Demo", entry.rawKey)
        assertTrue(config.backfillResolved(listOf(sample())))
        val text = File(folder, "recipe.yml").readText(Charsets.UTF_8)
        assertTrue(text.contains("recipe: '{[钻石,,钻石],[,,],[钻石,,钻石]}'"), text)
        assertTrue(text.contains("item: 钻石"), text)
        assertTrue(text.contains("item-id: diamond"), text)
        assertTrue(text.contains("amount: 2"), text)
        assertFalse(text.contains("Demo:"), text)
        assertFalse(text.contains("\\recipe.yml"), text)

        val reloaded = RecipeConfig(folder, logger)
        assertNull(reloaded.load())
        val resolved = reloaded.readEntries().entries.single()
        assertTrue(resolved.isFullyResolved)
        assertEquals("demo", resolved.name)
    }

    @Test
    fun `removes entries and leaves unrelated legacy nodes intact`(@TempDir dir: File) {
        val folder = File(dir, "RainyRecipe")
        folder.mkdirs()
        File(folder, "recipe.yml").writeText(
            """
            recipes:
              a:
                recipe: '{[钻石,,],[,,],[,,]}'
                item: 钻石
              b:
                recipe: '{[石头,,],[,,],[,,]}'
                item: 石头
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val config = RecipeConfig(folder, logger)
        assertNull(config.load())
        assertTrue(config.removeRecipe("a"))
        val entries = config.readEntries().entries
        assertEquals(listOf("b"), entries.map { it.name })
        assertFalse(config.removeRecipe("missing"))
    }

    @Test
    fun `rolls back memory when disk write fails`(@TempDir dir: File) {
        val folder = File(dir, "RainyRecipe")
        val config = RecipeConfig(folder, logger)
        assertNull(config.load())
        val blocker = File(folder, "recipe.yml.tmp")
        assertTrue(blocker.mkdirs())
        File(blocker, "block").writeText("x")
        assertFalse(config.setRecipe(sample("failed")))
        assertTrue(config.readEntries().entries.isEmpty())
        blocker.deleteRecursively()
        assertTrue(config.setRecipe(sample("ok")))
        assertEquals(listOf("ok"), config.readEntries().entries.map { it.name })
    }

    @Test
    fun `migrates and backs up legacy backslash path file merging primary first`(@TempDir dir: File) {
        val folder = File(dir, "RainyRecipe")
        folder.mkdirs()
        File(folder, "recipe.yml").writeText(
            """
            recipes:
              primary:
                recipe: '{[钻石,,],[,,],[,,]}'
                item: 钻石
              same:
                recipe: '{[钻石,,],[,,],[,,]}'
                item: 钻石
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val customLegacy = File(dir, "legacy-backslash-file.yml")
        customLegacy.writeText(
            """
            recipes:
              same:
                recipe: '{[石头,,],[,,],[,,]}'
                item: 石头
              legacy:
                recipe: '{[石头,,],[,,],[,,]}'
                item: 石头
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val config = RecipeConfig(folder, logger, customLegacy)
        assertNull(config.load())
        assertFalse(customLegacy.exists())
        assertEquals(listOf("primary", "same", "legacy"), config.readEntries().entries.map { it.name })
        // 主文件优先：same 仍保留 primary 的钻石
        val same = config.readEntries().entries.first { it.name == "same" }
        assertEquals("钻石", same.rawProduct)
        val backups = File(folder, "backups").listFiles()!!.map { it.name }
        assertTrue(backups.any { it.startsWith("legacy-recipe-") })
        assertNotNull(File(folder, "backups").listFiles()!!.firstOrNull { it.name.startsWith("recipe-") })
    }
}
