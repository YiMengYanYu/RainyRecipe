package top.rainydrm

import org.bukkit.command.CommandSender
import org.bukkit.command.PluginCommand
import org.bukkit.plugin.java.JavaPlugin
import top.rainydrm.command.RainyRecipeCommand
import top.rainydrm.config.RecipeConfig
import top.rainydrm.lang.AliasLoader
import top.rainydrm.lang.LanguageFetchResult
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

        recipeConfig = RecipeConfig(dataFolder, logger)
        recipeService = RecipeService(this, recipeConfig, catalog, logger)
        languageService = LanguageService(this, logger, dataFolder)

        val report = recipeService.reload()
        logger.info(
            "RainyRecipe 已启用：成功 ${report.successCount} 个配方，失败 ${report.failureCount} 个，等待语言数据 ${report.pendingCount} 个"
        )

        registerCommand()
        requestLanguageData()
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

    /**
     * /rainyrecipe reload：
     *  1. 重新读取用户别名和手动 zh_cn.json/版本缓存（只读本地文件）；
     *  2. 没有本地语言数据时启动异步下载，不卡主线程；
     *  3. 先移除本插件已注册的配方，再重新加载配置并报告数量。
     */
    private fun reloadAll(sender: CommandSender) {
        reloadCustomAliases()
        when (val local = languageService.loadLocalSynchronously()) {
            is LanguageFetchResult.Success -> {
                catalog.applyLanguage(local.data.translations)
                logger.info("使用${local.origin}重新加载语言数据")
            }
            is LanguageFetchResult.Failure -> {
                logger.info("重载时未找到可用的本地语言数据：${local.reason}；将异步尝试获取")
                requestLanguageData()
            }
        }
        val report = recipeService.reload()
        sender.sendMessage(
            "${RainyRecipeCommand.PREFIX}重载完成：成功 ${report.successCount} 个，失败 ${report.failureCount} 个，等待语言数据 ${report.pendingCount} 个。"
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

    private fun requestLanguageData() {
        languageService.fetchAsync { result ->
            when (result) {
                is LanguageFetchResult.Success -> {
                    catalog.applyLanguage(result.data.translations)
                    logger.info("中文语言数据就绪，来源：${result.origin}")
                    if (recipeService.lastReport.pendingCount > 0) {
                        val report = recipeService.reload()
                        logger.info(
                            "语言数据就绪后已自动重载配方：成功 ${report.successCount} 个，失败 ${report.failureCount} 个，仍等待 ${report.pendingCount} 个"
                        )
                    }
                }
                is LanguageFetchResult.Failure -> {
                    logger.warning(
                        "${result.reason}；插件继续运行，英文 ID 仍可使用。可将 zh_cn.json 放入 ${dataFolder.path} 后执行 /rainyrecipe reload。"
                    )
                }
            }
        }
    }
}
