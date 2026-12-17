package top.rainydrm.lang

import org.bukkit.configuration.file.YamlConfiguration
import java.io.Reader

data class AliasLoadResult(
    val aliases: Map<String, List<String>>,
    val problems: List<String>,
)

object AliasLoader {
    fun load(reader: Reader): AliasLoadResult {
        val aliases = LinkedHashMap<String, List<String>>()
        val problems = mutableListOf<String>()
        val yaml = YamlConfiguration.loadConfiguration(reader)
        val section = yaml.getConfigurationSection("aliases") ?: return AliasLoadResult(aliases, problems)
        for (rawName in section.getKeys(false)) {
            val name = rawName.trim()
            if (name.isEmpty()) {
                problems.add("第 $rawName 个别名为空，已跳过")
                continue
            }
            val value = section.get(rawName)
            val targets: List<String> = when (value) {
                is String -> listOf(value)
                is List<*> -> value.mapNotNull { it as? String }
                else -> {
                    problems.add("别名 [$name] 的目标必须是英文 ID（字符串）或 ID 列表，已跳过")
                    continue
                }
            }
            val cleaned = targets.map { it.trim() }.filter { it.isNotEmpty() }
            if (cleaned.isEmpty() || (value is List<*> && cleaned.size != value.size)) {
                problems.add("别名 [$name] 的目标列表为空或含有非字符串项，已跳过")
                continue
            }
            aliases[name] = cleaned
        }
        return AliasLoadResult(aliases, problems)
    }
}
