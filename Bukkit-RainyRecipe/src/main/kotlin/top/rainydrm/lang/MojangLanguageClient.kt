package top.rainydrm.lang

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration

class LanguageException(message: String) : Exception(message)

data class LanguageData(val translations: Map<String, String>)

/**
 * 只通过 Mojang 公共元数据和资源 CDN 获取 zh_cn.json，不访问客户端或 NMS。
 */
class MojangLanguageClient(
    private val manifestUrl: String = System.getProperty("rainyrecipe.language.manifestUrl", MANIFEST_URL),
    private val resourcesBaseUrl: String = System.getProperty(
        "rainyrecipe.language.resourcesBaseUrl",
        RESOURCES_BASE_URL,
    ).trimEnd('/'),
) {
    private val http: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    fun download(version: String): ByteArray {
        val manifest = getJson(manifestUrl)
        val versions = manifest.getAsJsonArray("versions")
            ?: throw LanguageException("Mojang 版本清单缺少 versions")
        val entry = versions.firstOrNull { it.asJsonObject.get("id")?.asString == version }?.asJsonObject
            ?: throw LanguageException("Mojang 版本清单中找不到版本 [$version]")
        val versionUrl = entry.requiredString("url")
        val versionJson = getJson(versionUrl)
        val assetIndexUrl = versionJson.getAsJsonObject("assetIndex")?.requiredString("url")
            ?: throw LanguageException("版本 json 缺少 assetIndex.url")
        val assetIndex = getJson(assetIndexUrl)
        val objects = assetIndex.getAsJsonObject("objects")
            ?: throw LanguageException("资源索引缺少 objects")
        val languageObject = objects.getAsJsonObject("minecraft/lang/zh_cn.json")?.asJsonObject
            ?: throw LanguageException("资源索引中找不到 minecraft/lang/zh_cn.json")
        val hash = languageObject.requiredString("hash")
        val expectedSize = languageObject.get("size")?.asLong
            ?: throw LanguageException("zh_cn.json 资源条目缺少 size")
        val bytes = getBytes("$resourcesBaseUrl/${hash.take(2)}/$hash")
        if (expectedSize >= 0 && bytes.size.toLong() != expectedSize) {
            throw LanguageException("zh_cn.json 大小校验失败：期望 $expectedSize，实际 ${bytes.size}")
        }
        val actualHash = MessageDigest.getInstance("SHA-1").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        if (!actualHash.equals(hash, ignoreCase = true)) {
            throw LanguageException("zh_cn.json SHA-1 校验失败：期望 $hash，实际 $actualHash")
        }
        return bytes
    }

    private fun getJson(url: String): JsonObject {
        val text = String(getBytes(url), Charsets.UTF_8)
        return try {
            JsonParser.parseString(text).asJsonObject
        } catch (e: Exception) {
            throw LanguageException("解析 JSON 失败（$url）：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun getBytes(url: String): ByteArray {
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(60))
            .header("User-Agent", USER_AGENT)
            .GET()
            .build()
        val response = try {
            http.send(request, HttpResponse.BodyHandlers.ofByteArray())
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw LanguageException("下载被中断（$url）")
        } catch (e: java.net.ConnectException) {
            throw LanguageException("网络请求失败（$url）：连接被拒绝")
        } catch (e: java.net.UnknownHostException) {
            throw LanguageException("网络请求失败（$url）：无法解析主机名")
        } catch (e: java.net.http.HttpTimeoutException) {
            throw LanguageException("网络请求失败（$url）：请求超时")
        } catch (e: Exception) {
            throw LanguageException("网络请求失败（$url）：${e.message ?: "未知错误"}")
        }
        if (response.statusCode() !in 200..299) {
            throw LanguageException("网络请求返回 HTTP ${response.statusCode()}（$url）")
        }
        return response.body()
    }

    private fun JsonObject.requiredString(name: String): String {
        val element = get(name)
        if (element == null || !element.isJsonPrimitive) {
            throw LanguageException("JSON 缺少字符串字段 $name")
        }
        return element.asString
    }

    companion object {
        const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        const val RESOURCES_BASE_URL = "https://resources.download.minecraft.net"
        const val USER_AGENT = "RainyRecipe/1.1.0 (Bukkit plugin; zh_cn language data)"

        fun parseLanguageJson(bytes: ByteArray): LanguageData {
            val root = try {
                JsonParser.parseString(String(bytes, Charsets.UTF_8)).asJsonObject
            } catch (e: Exception) {
                throw LanguageException("zh_cn.json 不是有效的 JSON：${e.message ?: e.javaClass.simpleName}")
            }
            val translations = LinkedHashMap<String, String>()
            for ((key, value) in root.entrySet()) {
                if (!key.startsWith("item.minecraft.") && !key.startsWith("block.minecraft.")) continue
                if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                    translations[key] = value.asString
                }
            }
            if (translations.isEmpty()) {
                throw LanguageException("zh_cn.json 中没有任何物品译名")
            }
            return LanguageData(translations)
        }
    }
}
