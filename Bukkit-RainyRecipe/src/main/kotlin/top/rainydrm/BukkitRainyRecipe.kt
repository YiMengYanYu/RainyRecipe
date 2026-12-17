package top.rainydrm

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.command.PluginCommand
import org.bukkit.plugin.java.JavaPlugin
import top.rainydrm.command.RainyRecipeCommand
import top.rainydrm.config.RecipeConfig
import top.rainydrm.lang.AliasLoader
import top.rainydrm.lang.LanguageLoadResult
import top.rainydrm.lang.LanguageService
import top.rainydrm.lang.MaterialCatalog
import top.rainydrm.recipe.RecipeService
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

class BukkitRainyRecipe : JavaPlugin() {
    private lateinit var catalog: MaterialCatalog
    private lateinit var recipeConfig: RecipeConfig
    private lateinit var recipeService: RecipeService
    private lateinit var languageService: LanguageService

    override fun onEnable() {
        dataFolder.mkdirs()
        catalog = MaterialCatalog(logger)
        ensureUserAliasFile()
        reloadCustomAliases()
        languageService = LanguageService(logger, dataFolder)
        loadLanguageData()

        recipeConfig = RecipeConfig(dataFolder, logger)
        recipeService = RecipeService(this, recipeConfig, catalog, logger)
        val report = recipeService.reload()
        logger.info(
            "RainyRecipe 已启用：成功 ${report.successCount} 个配方，失败 ${report.failureCount} 个"
        )

        registerCommand()
    }

    override fun onDisable() {
        if (::recipeService.isInitialized) {
            recipeService.unregisterAll()
        }
        logger.info("RainyRecipe 已关闭，已移除本插件注册的配方")
    }

    private fun registerCommand() {
        val command: PluginCommand? = getCommand("RainyRecipe")
        if (command == null) {
            logger.severe("plugin.yml 中缺少 RainyRecipe 命令注册")
            return
        }
        val executor = RainyRecipeCommand(this, recipeService, catalog, recipeConfig) { sender ->
            reloadAll(sender)
        }
        command.setExecutor(executor)
        command.tabCompleter = executor
    }

    private fun ensureUserAliasFile() {
        val file = File(dataFolder, "aliases.yml")
        if (file.exists()) return
        try {
            saveResource("aliases.yml", false)
        } catch (e: Exception) {
            logger.warning("创建默认 aliases.yml 失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun reloadCustomAliases() {
        val file = File(dataFolder, "aliases.yml")
        if (!file.isFile) {
            catalog.setCustomAliases(emptyMap())
            return
        }
        try {
            InputStreamReader(file.inputStream(), StandardCharsets.UTF_8).use { reader ->
                val result = AliasLoader.load(reader)
                catalog.setCustomAliases(result.aliases)
                for (problem in result.problems) {
                    logger.warning("aliases.yml：$problem")
                }
            }
        } catch (e: Exception) {
            logger.warning("读取 aliases.yml 失败，已忽略用户自定义别名：${e.message ?: e.javaClass.simpleName}")
            catalog.setCustomAliases(emptyMap())
        }
    }

    private fun loadLanguageData() {
        when (val result = languageService.load(Bukkit.getBukkitVersion())) {
            is LanguageLoadResult.Success -> catalog.applyLanguage(result.data.translations)
            is LanguageLoadResult.Failure -> logger.warning(
                "${result.reason}。可将手动 zh_cn.json 放入 ${dataFolder.path} 后执行 /rainyrecipe reload。"
            )
        }
    }

    /**
     * /rainyrecipe reload：
     *  1. 重读用户别名、内置压缩语言包及可选的手动 zh_cn.json（全部为本地数据）；
     *  2. 先移除本插件已注册的配方，再重新加载配置并报告成功/失败数量。
     */
    private fun reloadAll(sender: CommandSender) {
        reloadCustomAliases()
        loadLanguageData()
        val report = recipeService.reload()
        sender.sendMessage(
            "${RainyRecipeCommand.PREFIX}重载完成：成功 ${report.successCount} 个，失败 ${report.failureCount} 个。"
        )
        if (report.failureCount > 0) {
            for (problem in report.problems.take(5)) {
                sender.sendMessage("${RainyRecipeCommand.PREFIX}失败：$problem")
            }
            if (report.problems.size > 5) {
                sender.sendMessage("${RainyRecipeCommand.PREFIX}其余失败详情见控制台日志。")
            }
        }
    }
}
