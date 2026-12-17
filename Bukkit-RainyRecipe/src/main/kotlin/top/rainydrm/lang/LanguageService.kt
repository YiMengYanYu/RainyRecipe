package top.rainydrm.lang

import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger

sealed interface LanguageFetchResult {
    data class Success(
        val data: LanguageData,
        val origin: String,
        val usedNetwork: Boolean,
    ) : LanguageFetchResult

    data class Failure(val reason: String) : LanguageFetchResult
}

/**
 * 语言数据入口：
 *  - 手动文件 zh_cn.json 优先；
 *  - 其次按服务器版本缓存 lang/zh_cn-<version>.json，缓存存在不联网；
 *  - 都没有才异步下载并校验 SHA-1；
 *  - 回调固定在主线程执行，供注册配方使用。
 */
class LanguageService(
    private val plugin: JavaPlugin,
    private val logger: Logger,
    private val dataFolder: File,
    private val client: MojangLanguageClient = MojangLanguageClient(),
    private val versionProvider: () -> String = { extractMinecraftVersion(Bukkit.getBukkitVersion()) },
) {
    private val manualFile = File(dataFolder, "zh_cn.json")
    private val cacheFolder = File(dataFolder, "lang")
    private val inProgress = AtomicBoolean(false)

    fun cacheFileFor(version: String): File {
        val safe = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(cacheFolder, "zh_cn-$safe.json")
    }

    fun serverLanguageVersion(): String = versionProvider()

    /** 只读本地文件（手动文件优先，其次版本缓存），供 reload 命令同步使用。 */
    @Synchronized
    fun loadLocalSynchronously(): LanguageFetchResult {
        val version = serverLanguageVersion()
        manualFile.takeIf { it.isFile }?.let { file ->
            val result = readFile(file, "手动语言文件 ${file.name}", usedNetwork = false)
            if (result is LanguageFetchResult.Success) return result
            logger.warning((result as LanguageFetchResult.Failure).reason)
        }
        val cache = cacheFileFor(version).takeIf { it.isFile }
            ?: return LanguageFetchResult.Failure("本地没有 zh_cn.json 或版本 $version 的语言缓存")
        return readFile(cache, "版本缓存 ${cache.name}", usedNetwork = false)
    }

    /** 异步加载/下载，回调在主线程执行。已在进行时忽略重复请求。 */
    fun fetchAsync(callback: (LanguageFetchResult) -> Unit) {
        if (!inProgress.compareAndSet(false, true)) return
        val version = serverLanguageVersion()
        val pluginRef = plugin
        try {
            pluginRef.server.scheduler.runTaskAsynchronously(pluginRef, Runnable {
                val result = try {
                    fetchBlocking(version)
                } catch (e: Exception) {
                    LanguageFetchResult.Failure(
                        "获取中文语言数据失败（版本 $version）：${e.message ?: e.javaClass.simpleName}"
                    )
                }
                try {
                    if (!pluginRef.isEnabled) {
                        inProgress.set(false)
                        return@Runnable
                    }
                    pluginRef.server.scheduler.runTask(pluginRef, Runnable {
                        inProgress.set(false)
                        callback(result)
                    })
                } catch (e: Exception) {
                    inProgress.set(false)
                }
            })
        } catch (e: Exception) {
            inProgress.set(false)
            callback(LanguageFetchResult.Failure("无法启动异步语言加载任务：${e.message ?: e.javaClass.simpleName}"))
        }
    }

    private fun fetchBlocking(version: String): LanguageFetchResult {
        // 手动文件优先级最高，即使版本缓存已存在也先尝试手动文件。
        if (manualFile.isFile) {
            val manual = readFile(manualFile, "手动语言文件 ${manualFile.name}", usedNetwork = false)
            if (manual is LanguageFetchResult.Success) return manual
            logger.warning((manual as LanguageFetchResult.Failure).reason + "；继续尝试缓存/官方下载")
        }

        val cache = cacheFileFor(version)
        if (cache.isFile) {
            val cached = readFile(cache, "版本缓存 ${cache.name}", usedNetwork = false)
            if (cached is LanguageFetchResult.Success) return cached
            logger.warning((cached as LanguageFetchResult.Failure).reason + "；将尝试重新下载")
        }

        logger.info("本地没有可用的中文语言缓存，开始从 Mojang 下载版本 $version 的 zh_cn.json")
        return try {
            val bytes = client.download(version)
            val data = MojangLanguageClient.parseLanguageJson(bytes)
            cacheFolder.mkdirs()
            writeCache(cache, bytes)
            LanguageFetchResult.Success(data, "Mojang 官方下载（版本 $version）", usedNetwork = true)
        } catch (e: Exception) {
            LanguageFetchResult.Failure(
                "下载中文语言数据失败（版本 $version）：${e.message ?: e.javaClass.simpleName}"
            )
        }
    }

    private fun readFile(file: File, origin: String, usedNetwork: Boolean): LanguageFetchResult {
        return try {
            val bytes = file.readBytes()
            val data = MojangLanguageClient.parseLanguageJson(bytes)
            LanguageFetchResult.Success(data, origin, usedNetwork)
        } catch (e: Exception) {
            LanguageFetchResult.Failure("解析 $origin 失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun writeCache(target: File, bytes: ByteArray) {
        val temp = File(target.parentFile, target.name + ".tmp")
        try {
            Files.write(temp.toPath(), bytes)
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (e: IOException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            logger.warning("写入语言缓存 ${target.path} 失败：${e.message ?: e.javaClass.simpleName}")
            try {
                temp.delete()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        /**
         * Paper 26.x 的 getBukkitVersion() 形如 "26.1.1.build.29-R0.1-SNAPSHOT"，
         * 需要截出 Mojang 版本清单里的 "26.1.1"；1.20.x/1.21.x 同样适用。
         */
        fun extractMinecraftVersion(bukkitVersion: String): String {
            val value = bukkitVersion.trim()
            return Regex("^\\d+\\.\\d+(?:\\.\\d+)?").find(value)?.value
                ?: value.substringBefore('-')
        }
    }
}
