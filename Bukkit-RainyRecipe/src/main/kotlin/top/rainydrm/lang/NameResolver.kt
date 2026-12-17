package top.rainydrm.lang

import java.util.Locale

sealed interface NameResolution {
    data class Found(val materialId: String) : NameResolution
    data class Ambiguous(val candidates: List<String>) : NameResolution
    data class NotFound(val query: String) : NameResolution
}

/**
 * 纯逻辑的名称解析器，不依赖 Bukkit 服务端，便于单元测试。
 *
 * 查找顺序固定为：用户自定义别名 → 内置兼容别名 → 官方译名 → 英文 ID。
 */
class NameResolver(
    private val customAliases: Map<String, List<String>>,
    private val builtinAliases: Map<String, List<String>>,
    private val officialNames: Map<String, List<String>>,
    private val validItemIds: Set<String>,
) {
    fun resolve(input: String): NameResolution {
        val query = input.trim()
        if (query.isEmpty()) return NameResolution.NotFound(query)

        resolveAlias(customAliases[query])?.let { return NameResolution.Found(it) }
        resolveAlias(builtinAliases[query])?.let { return NameResolution.Found(it) }

        val official = officialNames[query].orEmpty().filter { it in validItemIds }.distinct()
        if (official.size == 1) return NameResolution.Found(official[0])
        if (official.size > 1) return NameResolution.Ambiguous(official.sorted())

        val id = normalizeId(query)
        if (id in validItemIds) return NameResolution.Found(id)
        return NameResolution.NotFound(query)
    }

    fun resolveAliasTargets(targets: List<String>?): String? {
        if (targets == null) return null
        return targets.asSequence().map(::normalizeId).firstOrNull { it in validItemIds }
    }

    private fun resolveAlias(targets: List<String>?): String? = resolveAliasTargets(targets)

    companion object {
        fun normalizeId(input: String): String {
            val lower = input.trim().lowercase(Locale.ROOT)
            return if (lower.startsWith("minecraft:")) lower.removePrefix("minecraft:") else lower
        }
    }
}
