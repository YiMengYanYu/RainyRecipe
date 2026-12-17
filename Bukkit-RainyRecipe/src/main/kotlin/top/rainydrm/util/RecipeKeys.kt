package top.rainydrm.util

import java.util.Locale

/**
 * 配方名称校验。
 *
 * NamespacedKey 只接受小写 key，且点号在 YAML 路径里会被当作层级，
 * 因此这里统一转小写，并只允许 [a-z0-9_-]。
 */
object RecipeKeys {
    const val NAMESPACE = "rainyrecipe"
    private val VALID = Regex("^[a-z0-9_-]+$")

    fun normalize(input: String): String = input.trim().lowercase(Locale.ROOT)

    fun normalizeOrNull(input: String): String? {
        val normalized = normalize(input)
        return normalized.takeIf { VALID.matches(it) }
    }

    fun requireValid(input: String): String {
        val normalized = normalize(input)
        if (!VALID.matches(normalized)) {
            throw RecipeException("配方名称只能包含小写英文字母、数字、下划线和连字符（输入会自动转为小写，不允许点号、斜杠和空格）")
        }
        return normalized
    }
}
