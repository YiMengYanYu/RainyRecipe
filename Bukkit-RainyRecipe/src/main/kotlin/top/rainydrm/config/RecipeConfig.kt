package top.rainydrm.config

import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import top.rainydrm.model.ConfigProblem
import top.rainydrm.model.ConfigReadResult
import top.rainydrm.model.RawRecipeEntry
import top.rainydrm.model.RecipeDefinition
import top.rainydrm.model.RecipeType
import top.rainydrm.util.RecipeKeys
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.logging.Logger

/**
 * recipe.yml 的唯一读写入口。
 *
 * 读写永远使用同一个 [recipeFile] 对象，不再手工拼接反斜杠路径。
 */
class RecipeConfig(
    private val folder: File,
    private val logger: Logger,
    private val legacyFile: File = defaultLegacyFile(folder),
) {
    val recipeFile: File = File(folder, "recipe.yml")
    private val backupFolder: File = File(folder, "backups")
    private var yaml: YamlConfiguration = YamlConfiguration()

    /**
     * 读取配置。返回 null 表示成功，否则返回错误原因（坏文件会保留，不会被覆盖）。
     */
    fun load(): String? {
        return try {
            ensureBaseFile()
            migrateLegacyFile()
            yaml = YamlConfiguration.loadConfiguration(recipeFile)
            null
        } catch (e: Exception) {
            yaml = YamlConfiguration()
            "读取 ${recipeFile.path} 失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** 逐条读取，单个坏条目只记录问题，不影响其余条目。 */
    fun readEntries(): ConfigReadResult {
        val entries = mutableListOf<RawRecipeEntry>()
        val problems = mutableListOf<ConfigProblem>()
        val root = try {
            yaml.getConfigurationSection("recipes")
        } catch (e: Exception) {
            problems.add(ConfigProblem("recipes", "读取 recipes 节点失败：${e.message ?: e.javaClass.simpleName}"))
            null
        } ?: return ConfigReadResult(entries, problems)

        val seenNames = HashMap<String, String>()
        for (rawKey in root.getKeys(false)) {
            val value = try {
                root.get(rawKey)
            } catch (e: Exception) {
                problems.add(ConfigProblem(rawKey, "读取条目失败：${e.message ?: e.javaClass.simpleName}"))
                continue
            }
            if (value !is ConfigurationSection) {
                problems.add(ConfigProblem(rawKey, "配置条目不是有效的 YAML 配置节"))
                continue
            }
            if (looksLikeRecipe(value)) {
                try {
                    val entry = parseEntry(rawKey, value, seenNames)
                    entries.add(entry)
                } catch (e: Exception) {
                    problems.add(ConfigProblem(rawKey, e.message ?: "配置格式错误"))
                }
            } else {
                val nested = mutableListOf<String>()
                collectNestedRecipes(value, rawKey, nested)
                if (nested.isNotEmpty()) {
                    for (dottedName in nested) {
                        problems.add(
                            ConfigProblem(
                                dottedName,
                                "配方名称含点号：YAML 会把点号当成层级，旧版本无法按该名称读回；已跳过，请改成英文、数字、下划线或连字符后重新添加",
                            )
                        )
                    }
                } else {
                    problems.add(ConfigProblem(rawKey, "配置条目缺少 recipe/item 字段"))
                }
            }
        }
        return ConfigReadResult(entries, problems)
    }

    fun findByNormalizedName(name: String): String? {
        val root = yaml.getConfigurationSection("recipes") ?: return null
        for (rawKey in root.getKeys(false)) {
            val value = root.get(rawKey)
            if (value is ConfigurationSection && looksLikeRecipe(value) &&
                RecipeKeys.normalizeOrNull(rawKey) == name
            ) {
                return rawKey
            }
        }
        return null
    }

    fun hasRecipe(name: String): Boolean = findByNormalizedName(name) != null

    /**
     * 新增或覆盖配方。保存失败会回滚内存中的 YAML，调用方不需要再处理半保存状态。
     */
    fun setRecipe(record: RecipeDefinition): Boolean {
        val previous = yaml.saveToString()
        try {
            val oldRawKey = findByNormalizedName(record.name)
            if (oldRawKey != null && oldRawKey != record.name) {
                yaml.set("recipes.$oldRawKey", null)
            }
            yaml.set("recipes.${record.name}", null)
            val section = yaml.createSection("recipes.${record.name}")
            section.set("type", record.type.configName)
            record.rawStructure?.let { section.set("recipe", it) }
            section.set("ingredients-id", record.ingredientIds())
            record.rawProduct?.let { section.set("item", it) }
            section.set("item-id", record.productId)
            section.set("amount", record.amount)
            if (saveAtomically()) return true
        } catch (e: Exception) {
            logger.warning("写入配方配置失败：${e.message ?: e.javaClass.simpleName}")
        }
        restore(previous)
        return false
    }

    /**
     * 删除配方条目。保存失败时回滚内存配置。
     */
    fun removeRecipe(name: String): Boolean {
        val previous = yaml.saveToString()
        try {
            val rawKey = findByNormalizedName(name) ?: return false
            yaml.set("recipes.$rawKey", null)
            if (saveAtomically()) return true
        } catch (e: Exception) {
            logger.warning("删除配方配置失败：${e.message ?: e.javaClass.simpleName}")
        }
        restore(previous)
        return false
    }

    /**
     * 给旧配方补写 type / ingredients-id / item-id / amount，保留原有 recipe 与 item 中文字段。
     * 全部成功加载后才调用；一次批量保存，失败则整体回滚。
     */
    fun backfillResolved(records: List<RecipeDefinition>): Boolean {
        if (records.isEmpty()) return true
        val previous = yaml.saveToString()
        var changed = false
        try {
            for (record in records) {
                val originalRawKey = findByNormalizedName(record.name) ?: continue
                val section = yaml.getConfigurationSection("recipes.$originalRawKey") ?: continue
                if (originalRawKey != record.name) {
                    // getValues(false) 可能是视图；先复制，避免删除旧 key 时把值一起清空。
                    val values = LinkedHashMap<String, Any?>(section.getValues(false))
                    yaml.set("recipes.$originalRawKey", null)
                    for ((field, value) in values) {
                        yaml.set("recipes.${record.name}.$field", value)
                    }
                    changed = true
                }
                val path = "recipes.${record.name}"
                if (!yaml.contains("$path.type")) {
                    yaml.set("$path.type", record.type.configName)
                    changed = true
                }
                if (!yaml.contains("$path.ingredients-id")) {
                    yaml.set("$path.ingredients-id", record.ingredientIds())
                    changed = true
                }
                if (!yaml.contains("$path.item-id")) {
                    yaml.set("$path.item-id", record.productId)
                    changed = true
                }
                if (!yaml.contains("$path.amount")) {
                    yaml.set("$path.amount", record.amount)
                    changed = true
                }
                // 保留 recipe、item 原字段，不因为补写 ID 而覆盖用户写下的中文。
            }
            if (!changed) return true
            if (saveAtomically()) return true
        } catch (e: Exception) {
            logger.warning("补写配方英文 ID 失败：${e.message ?: e.javaClass.simpleName}")
        }
        restore(previous)
        return false
    }

    private fun parseEntry(
        rawKey: String,
        section: ConfigurationSection,
        seenNames: MutableMap<String, String>,
    ): RawRecipeEntry {
        val normalized = RecipeKeys.normalizeOrNull(rawKey)
            ?: throw IllegalArgumentException(
                if (rawKey.contains('.')) {
                    "配方名称含点号：YAML 会把它当成层级，无法按原名称读回；请改成英文、数字、下划线或连字符"
                } else {
                    "配方名称只能包含英文字母、数字、下划线和连字符"
                }
            )
        val duplicateOf = seenNames.putIfAbsent(normalized, rawKey)
        if (duplicateOf != null) {
            throw IllegalArgumentException("配方名称与已有条目 [$duplicateOf] 冲突（大小写不同也会视为同名）")
        }

        val hasType = section.contains("type")
        val type = if (!hasType) {
            RecipeType.SHAPED
        } else {
            val value = section.get("type")
            if (value !is String) throw IllegalArgumentException("type 必须是 shaped 或 shapeless")
            RecipeType.fromConfig(value.trim().lowercase(Locale.ROOT))
                ?: throw IllegalArgumentException("未知的配方类型 [${value}]，只能是 shaped 或 shapeless")
        }

        fun optionalString(field: String): String? {
            if (!section.contains(field)) return null
            val value = section.get(field)
            if (value !is String) throw IllegalArgumentException("$field 必须是字符串")
            return value
        }

        val rawStructure = optionalString("recipe")
        val rawProduct = optionalString("item")
        val itemId = optionalString("item-id")?.trim()?.also {
            if (it.isEmpty()) throw IllegalArgumentException("item-id 不能为空")
        }
        val ingredientIds = if (!section.contains("ingredients-id")) {
            null
        } else {
            val value = section.get("ingredients-id")
            if (value !is List<*>) throw IllegalArgumentException("ingredients-id 必须是字符串列表")
            value.mapIndexed { index, element ->
                if (element !is String) throw IllegalArgumentException("ingredients-id 第 ${index + 1} 项必须是字符串")
                element.trim()
            }
        }
        val hasAmount = section.contains("amount")
        val amount = if (!hasAmount) null else parseAmount(section.get("amount"))

        if (itemId == null && rawProduct.isNullOrBlank()) {
            throw IllegalArgumentException("缺少产物：item 或 item-id 至少需要填写一个")
        }
        if (ingredientIds == null && rawStructure.isNullOrBlank()) {
            throw IllegalArgumentException("缺少配方结构：需要 recipe 字段")
        }

        return RawRecipeEntry(
            rawKey = rawKey,
            name = normalized,
            type = type,
            rawStructure = rawStructure,
            rawProduct = rawProduct,
            itemId = itemId,
            ingredientIds = ingredientIds,
            amount = amount,
            hasExplicitType = hasType,
            hasExplicitAmount = hasAmount,
        )
    }

    private fun parseAmount(value: Any?): Int {
        val number: Long = when (value) {
            is Int -> return value
            is Long -> value
            is Number -> {
                val double = value.toDouble()
                if (double.isNaN() || double.isInfinite() || double != Math.floor(double)) {
                    throw IllegalArgumentException("amount 必须是整数")
                }
                double.toLong()
            }
            is String -> value.trim().toLongOrNull()
                ?: throw IllegalArgumentException("amount 必须是整数")
            else -> throw IllegalArgumentException("amount 必须是整数")
        }
        if (number !in Int.MIN_VALUE..Int.MAX_VALUE) {
            throw IllegalArgumentException("amount 超出整数范围")
        }
        return number.toInt()
    }

    private fun looksLikeRecipe(section: ConfigurationSection): Boolean {
        return section.contains("recipe") || section.contains("item") ||
            section.contains("item-id") || section.contains("type") ||
            section.contains("ingredients-id") || section.contains("amount")
    }

    private fun collectNestedRecipes(section: ConfigurationSection, path: String, out: MutableList<String>) {
        for (key in section.getKeys(false)) {
            val child = section.get(key) as? ConfigurationSection ?: continue
            val childPath = "$path.$key"
            if (looksLikeRecipe(child)) {
                out.add(childPath)
            } else {
                collectNestedRecipes(child, childPath, out)
            }
        }
    }

    private fun ensureBaseFile() {
        if (!folder.exists() && !folder.mkdirs()) {
            throw IOException("无法创建数据目录 ${folder.path}")
        }
        if (!recipeFile.exists()) {
            recipeFile.writeText("recipes:\n", Charsets.UTF_8)
        }
    }

    /**
     * Linux 旧版本曾把 recipes 写到 plugins/RainyRecipe\recipe.yml（文件名带反斜杠）。
     * Windows 上旧路径本来就是正常文件，因此先比较规范化路径，避免自己和自己合并。
     */
    private fun migrateLegacyFile() {
        if (!legacyFile.exists() || !legacyFile.isFile) return
        if (legacyFile.canonicalFile == recipeFile.canonicalFile) return
        try {
            if (!backupFolder.exists() && !backupFolder.mkdirs()) {
                throw IOException("无法创建备份目录 ${backupFolder.path}")
            }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date())
            val legacyBackup = File(backupFolder, "legacy-recipe-$stamp.yml")
            Files.copy(legacyFile.toPath(), legacyBackup.toPath(), StandardCopyOption.REPLACE_EXISTING)
            if (recipeFile.exists()) {
                Files.copy(
                    recipeFile.toPath(),
                    File(backupFolder, "recipe-$stamp.yml").toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            val legacyYaml = YamlConfiguration.loadConfiguration(legacyFile)
            val primaryYaml = if (recipeFile.exists()) YamlConfiguration.loadConfiguration(recipeFile) else YamlConfiguration()
            val legacyRecipes = legacyYaml.getConfigurationSection("recipes")
            if (legacyRecipes != null) {
                val primaryRecipes = primaryYaml.getConfigurationSection("recipes")
                val primaryKeys = primaryRecipes?.getKeys(false)?.toSet() ?: emptySet()
                for (key in legacyRecipes.getKeys(false)) {
                    if (key !in primaryKeys) {
                        val value = legacyRecipes.getValues(false)[key]
                        primaryYaml.set("recipes.$key", value)
                    }
                }
            }
            if (!saveYamlAtomically(primaryYaml)) {
                throw IOException("合并后的 recipe.yml 写入失败")
            }
            Files.deleteIfExists(legacyFile.toPath())
            logger.info("已将旧路径配方文件合并到 ${recipeFile.path}，原文件备份为 ${legacyBackup.path}")
        } catch (e: Exception) {
            logger.warning("迁移旧路径配方文件失败，原文件保留：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun restore(previous: String) {
        try {
            yaml = YamlConfiguration.loadConfiguration(StringReader(previous))
        } catch (e: Exception) {
            logger.warning("回滚内存配置失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun saveAtomically(): Boolean {
        val ok = saveYamlAtomically(yaml)
        if (!ok) logger.warning("保存 ${recipeFile.path} 失败，已尝试回滚内存配置")
        return ok
    }

    private fun saveYamlAtomically(config: YamlConfiguration): Boolean {
        val temp = File(folder, "recipe.yml.tmp")
        return try {
            if (!folder.exists()) folder.mkdirs()
            config.save(temp)
            try {
                Files.move(
                    temp.toPath(),
                    recipeFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), recipeFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (e: IOException) {
                // 有些 Windows 文件系统/杀软会拒绝 ATOMIC_MOVE；同目录普通替换仍是原子的。
                Files.move(temp.toPath(), recipeFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } catch (e: Exception) {
            logger.warning("写入 ${recipeFile.path} 失败：${e.message ?: e.javaClass.simpleName}")
            try {
                temp.delete()
            } catch (_: Exception) {
            }
            false
        }
    }

    companion object {
        fun defaultLegacyFile(folder: File): File {
            val parent = folder.absoluteFile.parentFile ?: return File(folder, "recipe.yml")
            // 在 Linux/macOS 上反斜杠是普通字符，正好对应旧版写出的文件名。
            return File(parent, folder.name + "\\recipe.yml")
        }
    }
}
