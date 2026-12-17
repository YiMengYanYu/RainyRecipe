package top.rainydrm.lang

import org.bukkit.Material
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.logging.Logger

/**
 * 物品名称目录：把官方语言数据、内置别名和用户别名组装成不可变索引。
 * 所有 Bukkit Material 访问都在主线程完成。
 */
class MaterialCatalog(private val logger: Logger) {
    private data class State(
        val resolver: NameResolver,
        val officialDisplay: Map<String, String>,
        val languageLoaded: Boolean,
        val completionNames: List<String>,
    )

    private val validMaterials: Map<String, Material> = buildMap {
        for (material in Material.values()) {
            if (material != Material.AIR && material.isItem) {
                put(material.name.lowercase(Locale.ROOT), material)
            }
        }
    }
    private val validItemIds: Set<String> = validMaterials.keys
    private var builtinAliases: Map<String, List<String>> = emptyMap()
    private var customAliases: Map<String, List<String>> = emptyMap()
    private var officialNames: Map<String, List<String>> = emptyMap()
    private var officialDisplay: Map<String, String> = emptyMap()
    private var languageLoaded: Boolean = false

    @Volatile
    private var state: State = State(
        resolver = NameResolver(emptyMap(), emptyMap(), emptyMap(), validItemIds),
        officialDisplay = emptyMap(),
        languageLoaded = false,
        completionNames = validItemIds.sorted(),
    )

    init {
        loadBuiltinAliases()
        rebuild()
    }

    private fun loadBuiltinAliases() {
        val stream = javaClass.classLoader.getResourceAsStream("aliases_zh.yml")
        if (stream == null) {
            logger.warning("未找到内置别名资源 aliases_zh.yml，旧中文名可能无法识别")
            builtinAliases = emptyMap()
            return
        }
        try {
            stream.use { input ->
                val result = AliasLoader.load(InputStreamReader(input, StandardCharsets.UTF_8))
                builtinAliases = result.aliases
                for (problem in result.problems) logger.warning("内置别名配置：$problem")
            }
        } catch (e: Exception) {
            logger.warning("读取内置别名资源失败：${e.message ?: e.javaClass.simpleName}")
            builtinAliases = emptyMap()
        }
    }

    fun setCustomAliases(aliases: Map<String, List<String>>) {
        customAliases = aliases
        rebuild()
    }

    /** 用官方 zh_cn 数据重建名称索引。必须在主线程调用。 */
    fun applyLanguage(translations: Map<String, String>) {
        val names = LinkedHashMap<String, MutableList<String>>()
        val display = LinkedHashMap<String, String>()
        for ((key, rawValue) in translations) {
            val id = when {
                key.startsWith("item.minecraft.") -> key.removePrefix("item.minecraft.")
                key.startsWith("block.minecraft.") -> key.removePrefix("block.minecraft.")
                else -> continue
            }.lowercase(Locale.ROOT)
            if (id !in validItemIds) continue
            val material = Material.matchMaterial(id, false) ?: continue
            if (!material.isItem || material == Material.AIR) continue
            val name = rawValue.trim()
            if (name.isEmpty()) continue
            names.getOrPut(name) { mutableListOf() }.add(id)
            display.putIfAbsent(id, name)
        }
        officialNames = names.mapValues { (_, ids) -> ids.distinct() }
        officialDisplay = display
        languageLoaded = true
        rebuild()
        logger.info("已加载中文语言数据：${officialDisplay.size} 个物品译名")
    }

    fun clearLanguage() {
        officialNames = emptyMap()
        officialDisplay = emptyMap()
        languageLoaded = false
        rebuild()
    }

    private fun rebuild() {
        val resolver = NameResolver(customAliases, builtinAliases, officialNames, validItemIds)
        val completions = sortedSetOf<String>()
        completions.addAll(validItemIds)
        for (name in builtinAliases.keys) {
            if (resolver.resolve(name) is NameResolution.Found) completions.add(name)
        }
        for (name in customAliases.keys) {
            if (resolver.resolve(name) is NameResolution.Found) completions.add(name)
        }
        for (name in officialNames.keys) {
            if (resolver.resolve(name) is NameResolution.Found) completions.add(name)
        }
        state = State(
            resolver = resolver,
            officialDisplay = officialDisplay,
            languageLoaded = languageLoaded,
            completionNames = completions.toList(),
        )
    }

    fun resolve(query: String): NameResolution = state.resolver.resolve(query)

    fun hasLanguage(): Boolean = state.languageLoaded

    fun normalizeId(input: String): String = NameResolver.normalizeId(input)

    /** 严格按已注册物品 ID 获取 Material，不经过别名。 */
    fun materialById(input: String): Material? {
        val id = normalizeId(input)
        val material = validMaterials[id] ?: return null
        return material.takeIf { it.isItem && it != Material.AIR }
    }

    /**
     * 用于命令展示的中文名：旧别名/自定义别名与目标一致时优先保留用户输入的中文，
     * 否则使用官方译名；语言数据不可用时退回保存时的名称或英文 ID。
     */
    fun displayName(materialId: String, fallback: String? = null): String {
        val id = normalizeId(materialId)
        val stored = fallback?.trim().orEmpty()
        if (stored.isNotEmpty() && stored.any { isCjk(it) }) {
            val resolved = resolve(stored)
            if (resolved is NameResolution.Found && resolved.materialId == id) return stored
        }
        state.officialDisplay[id]?.let { return it }
        return stored.ifEmpty { id }
    }

    fun completionNames(prefix: String): List<String> {
        val value = prefix.trim()
        val matched = state.completionNames.asSequence()
            .filter {
                it.startsWith(value, ignoreCase = true) ||
                    (value.isNotEmpty() && it.contains(value, ignoreCase = true))
            }
            .toList()
        // 空前缀时优先给出中文名称，避免 100 个上限全被英文 ID 占满。
        if (value.isEmpty()) {
            val chinese = matched.filter { name -> name.any { isCjk(it) } }
            val others = matched.filter { name -> name.none { isCjk(it) } }
            return (chinese + others).take(100)
        }
        return matched.take(100)
    }

    private fun isCjk(ch: Char): Boolean = ch in '\u4e00'..'\u9fff' || ch in '\u3400'..'\u4dbf'
}
