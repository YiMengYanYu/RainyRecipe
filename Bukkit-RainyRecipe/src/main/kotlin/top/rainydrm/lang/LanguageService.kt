package top.rainydrm.lang

import java.io.File
import java.io.InputStream
import java.util.logging.Logger

sealed interface LanguageLoadResult {
    data class Success(
        val data: LanguageData,
        val origin: String,
        val selectedVersion: String,
    ) : LanguageLoadResult

    data class Failure(val reason: String) : LanguageLoadResult
}

/**
 * 纯本地语言数据入口：
 *  - 从插件内置的压缩全版本语言包中按服务端版本选择对应标记和增量；
 *  - 如果管理员手动放置了 plugins/RainyRecipe/zh_cn.json，则用其覆盖/补充；
 *  - 全程不访问网络，不卡主线程，也没有下载失败等待。
 */
class LanguageService(
    private val logger: Logger,
    private val dataFolder: File,
    private val bundledStream: () -> InputStream? = {
        LanguageService::class.java.classLoader.getResourceAsStream(LanguageBundleCodec.RESOURCE)
    },
) {
    private val manualFile = File(dataFolder, "zh_cn.json")
    private val bundled: BundledLanguagePack? = try {
        val stream = bundledStream() ?: throw LanguageException("classpath 中找不到 ${LanguageBundleCodec.RESOURCE}")
        stream.use { LanguageBundleCodec.loadBundled(it) }
    } catch (e: Exception) {
        logger.warning("读取内置合并语言包失败：${e.message ?: e.javaClass.simpleName}")
        null
    }

    fun load(bukkitVersion: String): LanguageLoadResult {
        val selectedVersion = extractMinecraftVersion(bukkitVersion)
        val translations = LinkedHashMap<String, String>()
        var origin = "内置合并语言包（版本标记 $selectedVersion）"
        if (bundled != null) {
            translations.putAll(bundled.translationsFor(selectedVersion))
        }
        if (manualFile.isFile) {
            try {
                val manual = LanguageBundleCodec.parseManualJson(manualFile.readBytes())
                translations.putAll(manual)
                origin += " + 手动 zh_cn.json（${manual.size} 条）"
            } catch (e: Exception) {
                logger.warning("读取手动 zh_cn.json 失败，继续使用内置语言包：${e.message ?: e.javaClass.simpleName}")
            }
        }
        if (translations.isEmpty()) {
            return LanguageLoadResult.Failure("内置合并语言包不可用，且没有可用的手动 zh_cn.json；英文 ID 仍可使用")
        }
        logger.info("语言数据来源：$origin，共 ${translations.size} 条物品译名")
        return LanguageLoadResult.Success(LanguageData(translations), origin, selectedVersion)
    }

    companion object {
        /**
         * Paper 26.x 的 getBukkitVersion() 形如 "26.1.1.build.29-R0.1-SNAPSHOT"，
         * 需要截出语言包版本标记里的 "26.1.1"；1.20.x/1.21.x 同样适用。
         */
        fun extractMinecraftVersion(bukkitVersion: String): String {
            val value = bukkitVersion.trim()
            return Regex("^\\d+\\.\\d+(?:\\.\\d+)?").find(value)?.value
                ?: value.substringBefore('-')
        }
    }
}
