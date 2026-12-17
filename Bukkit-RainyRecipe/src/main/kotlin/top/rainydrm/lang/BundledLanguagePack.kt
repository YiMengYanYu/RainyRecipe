package top.rainydrm.lang

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

data class LanguageData(val translations: Map<String, String>)

class LanguageException(message: String) : Exception(message)

/**
 * 内置全版本中文语言包。
 *
 * 所有 1.20.1+ 正式版共用一份压缩资源，磁盘上只保存一次公共译名；
 * [overrides] 只记录某版本相对上一版本新增、修改或删除的键（null 表示删除），
 * 运行时根据服务端版本选择不高于它的最新版本标记并应用增量。
 */
data class BundledLanguagePack(
    val baseVersion: String,
    val versions: List<String>,
    val base: Map<String, String>,
    val overrides: Map<String, Map<String, String?>>,
) {
    fun translationsFor(serverVersion: String): Map<String, String> {
        val target = compareVersions(serverVersion, baseVersion).let { if (it < 0) baseVersion else serverVersion }
        var selected = baseVersion
        for (version in versions) {
            if (compareVersions(version, target) <= 0 && compareVersions(version, selected) > 0) {
                selected = version
            }
        }
        val result = LinkedHashMap(base)
        for (version in versions) {
            if (compareVersions(version, baseVersion) > 0 && compareVersions(version, selected) <= 0) {
                val delta = overrides[version] ?: continue
                for ((key, value) in delta) {
                    if (value == null) result.remove(key) else result[key] = value
                }
            }
        }
        return result
    }

    companion object {
        /** 只比较纯数字版本段（1.20.1、26.1、26.1.2 等），缺失段按 0 处理。 */
        fun compareVersions(left: String, right: String): Int {
            val a = versionParts(left)
            val b = versionParts(right)
            for (index in 0 until maxOf(a.size, b.size)) {
                val diff = a.getOrElse(index) { 0 } - b.getOrElse(index) { 0 }
                if (diff != 0) return diff
            }
            return 0
        }

        private fun versionParts(value: String): List<Int> =
            value.trim().substringBefore('-').split('.').map { part ->
                Regex("^\\d+").find(part)?.value?.toIntOrNull() ?: 0
            }
    }
}

object LanguageBundleCodec {
    const val RESOURCE = "lang/zh_cn_versions.json.gz"
    private const val MAX_BUNDLE_BYTES = 16 * 1024 * 1024

    fun loadBundled(stream: InputStream): BundledLanguagePack {
        val root = try {
            GZIPInputStream(stream).use { gzip ->
                JsonParser.parseReader(InputStreamReader(gzip, StandardCharsets.UTF_8)).asJsonObject
            }
        } catch (e: Exception) {
            throw LanguageException("内置合并语言包不是有效的 gzip JSON：${e.message ?: e.javaClass.simpleName}")
        }
        val schema = root.get("schema")?.takeIf { it.isJsonPrimitive }?.asInt
        if (schema != 1) throw LanguageException("不支持的内置语言包格式版本：${schema ?: "缺失"}")
        val baseVersion = root.get("baseVersion")?.takeIf { it.isJsonPrimitive }?.asString
            ?: throw LanguageException("内置语言包缺少 baseVersion")
        val versionsArray = root.getAsJsonArray("versions")
            ?: throw LanguageException("内置语言包缺少 versions")
        val versions = versionsArray.mapIndexed { index, element ->
            if (!element.isJsonPrimitive) throw LanguageException("versions 第 ${index + 1} 项不是字符串")
            element.asString
        }
        if (versions.isEmpty()) throw LanguageException("内置语言包 versions 为空")
        val baseObject = root.getAsJsonObject("base")
            ?: throw LanguageException("内置语言包缺少 base")
        val base = parseTranslationObject(baseObject)
        val overrides = LinkedHashMap<String, Map<String, String?>>()
        root.getAsJsonObject("overrides")?.let { overrideRoot ->
            for ((version, deltaElement) in overrideRoot.entrySet()) {
                if (!deltaElement.isJsonObject) throw LanguageException("内置语言包 overrides.$version 不是对象")
                val delta = LinkedHashMap<String, String?>()
                for ((key, value) in deltaElement.asJsonObject.entrySet()) {
                    delta[key] = when {
                        value.isJsonNull -> null
                        value.isJsonPrimitive && value.asJsonPrimitive.isString -> value.asString
                        else -> throw LanguageException("内置语言包 overrides.$version.$key 不是字符串或 null")
                    }
                }
                overrides[version] = delta
            }
        }
        return BundledLanguagePack(baseVersion, versions, base, overrides)
    }

    fun parseManualJson(bytes: ByteArray): Map<String, String> {
        if (bytes.size > MAX_BUNDLE_BYTES) {
            throw LanguageException("zh_cn.json 过大（${bytes.size} 字节）")
        }
        val root = try {
            JsonParser.parseString(String(bytes, StandardCharsets.UTF_8)).asJsonObject
        } catch (e: Exception) {
            throw LanguageException("zh_cn.json 不是有效的 JSON：${e.message ?: e.javaClass.simpleName}")
        }
        val translations = parseTranslationObject(root)
        if (translations.isEmpty()) {
            throw LanguageException("zh_cn.json 中没有任何物品译名")
        }
        return translations
    }

    private fun parseTranslationObject(root: JsonObject): Map<String, String> {
        val translations = LinkedHashMap<String, String>()
        for ((key, value) in root.entrySet()) {
            if (!key.startsWith("item.minecraft.") && !key.startsWith("block.minecraft.")) continue
            if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                translations[key] = value.asString
            }
        }
        return translations
    }
}
