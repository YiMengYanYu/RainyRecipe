package top.rainydrm.recipe

import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapedRecipe
import org.bukkit.inventory.ShapelessRecipe
import org.bukkit.plugin.java.JavaPlugin
import top.rainydrm.config.RecipeConfig
import top.rainydrm.lang.MaterialCatalog
import top.rainydrm.lang.NameResolution
import top.rainydrm.model.IngredientSlot
import top.rainydrm.model.RawRecipeEntry
import top.rainydrm.model.RecipeDefinition
import top.rainydrm.model.RecipeLayout
import top.rainydrm.model.RecipeType
import top.rainydrm.util.PendingLanguageException
import top.rainydrm.util.RecipeException
import top.rainydrm.util.RecipeKeys
import top.rainydrm.util.RecipeParser
import java.util.logging.Logger

data class OperationResult(
    val success: Boolean,
    val message: String,
    val name: String? = null,
)

data class ReloadReport(
    val successCount: Int,
    val failureCount: Int,
    val pendingCount: Int,
    val problems: List<String>,
    val pendingNames: List<String>,
)

data class RecipeSummary(
    val name: String,
    val type: RecipeType,
    val productId: String,
    val productName: String,
    val amount: Int,
)

/**
 * 负责把配置/命令转换成服务端配方，并维护本插件注册过的配方集合。
 * 所有 Bukkit 操作都在主线程，且在 reload/disable 时只移除自己注册过的 key。
 */
class RecipeService(
    private val plugin: JavaPlugin,
    private val config: RecipeConfig,
    private val catalog: MaterialCatalog,
    private val logger: Logger,
) {
    private val registeredKeys = LinkedHashMap<String, NamespacedKey>()
    private val definitions = LinkedHashMap<String, RecipeDefinition>()

    var lastReport: ReloadReport = ReloadReport(0, 0, 0, emptyList(), emptyList())
        private set

    fun reload(): ReloadReport {
        unregisterAll()
        definitions.clear()

        val configError = config.load()
        if (configError != null) {
            logger.warning("加载配方配置失败：$configError")
            val problems = listOf(configError)
            return ReloadReport(0, 1, 0, problems, emptyList()).also { lastReport = it }
        }

        val read = config.readEntries()
        val problems = mutableListOf<String>()
        for (problem in read.problems) {
            val text = "[${problem.name}] ${problem.reason}"
            problems.add(text)
            logger.warning("跳过配方配置 $text")
        }

        var success = 0
        var failure = read.problems.size
        var pending = 0
        val pendingNames = mutableListOf<String>()
        val resolvedLegacy = mutableListOf<RecipeDefinition>()

        for (entry in read.entries) {
            try {
                val definition = buildDefinition(entry)
                val recipe = createBukkitRecipe(definition)
                val key = NamespacedKey(plugin, definition.name)
                if (Bukkit.getRecipe(key) != null) {
                    throw RecipeException("服务端已存在同名配方，已跳过")
                }
                if (!Bukkit.addRecipe(recipe)) {
                    throw RecipeException("服务端拒绝注册该配方")
                }
                registeredKeys[definition.name] = key
                definitions[definition.name] = definition
                revealToOnlinePlayers(key)
                success++
                if (!entry.isFullyResolved) resolvedLegacy.add(definition)
            } catch (e: PendingLanguageException) {
                pending++
                pendingNames.add(entry.name)
                logger.info("配方 [${entry.name}] 暂时跳过：${e.message}；中文语言数据就绪后会自动重新加载")
            } catch (e: Exception) {
                failure++
                val reason = e.message ?: e.javaClass.simpleName
                val text = "[${entry.name}] $reason"
                problems.add(text)
                logger.warning("加载配方 ${entry.name} 失败：$reason")
            }
        }

        if (resolvedLegacy.isNotEmpty()) {
            if (!config.backfillResolved(resolvedLegacy)) {
                val text = "旧配方已加载，但补写英文 ID 保存失败（已保留原配置，详见日志）"
                problems.add(text)
                logger.warning(text)
            }
        }
        val report = ReloadReport(success, failure, pending, problems, pendingNames)
        lastReport = report
        logger.info("配方加载完成：成功 $success 个，失败 $failure 个，等待语言数据 $pending 个")
        return report
    }

    fun add(
        nameInput: String,
        type: RecipeType,
        structure: String,
        product: String,
        amountInput: Int?,
    ): OperationResult {
        return try {
            val name = RecipeKeys.requireValid(nameInput)
            val productMat = resolveForAdd(product, "产物")
            val productId = productMat.first
            val material = productMat.second
            val amount = amountInput ?: 1
            val maxStack = ItemStack(material).maxStackSize
            if (amount < 1 || amount > maxStack) {
                throw RecipeException("产物数量必须在 1 到 $maxStack 之间（当前 $amount）")
            }

            val layout = when (type) {
                RecipeType.SHAPED -> buildShapedLayoutForAdd(structure)
                RecipeType.SHAPELESS -> buildShapelessLayoutForAdd(structure)
            }
            val definition = RecipeDefinition(
                name = name,
                type = type,
                rawStructure = structure,
                rawProduct = product,
                productId = productId,
                amount = amount,
                layout = layout,
            )
            val key = NamespacedKey(plugin, name)
            if (config.hasRecipe(name) || registeredKeys.containsKey(name) || Bukkit.getRecipe(key) != null) {
                throw RecipeException("配方 [$name] 已存在，请换一个名称或先删除旧配方")
            }
            val recipe = createBukkitRecipe(definition)
            if (!Bukkit.addRecipe(recipe)) {
                throw RecipeException("服务端拒绝注册配方 [$name]")
            }
            registeredKeys[name] = key
            if (!config.setRecipe(definition)) {
                // 保存失败必须回滚服务端注册，保持内存与磁盘一致。
                Bukkit.removeRecipe(key)
                registeredKeys.remove(name)
                throw RecipeException("保存配方配置失败，已回滚服务端注册（请查看控制台日志）")
            }
            definitions[name] = definition
            revealToOnlinePlayers(key)
            OperationResult(
                true,
                "添加配方 [$name] 成功（产物：${catalog.displayName(productId, product)} ×$amount）",
                name,
            )
        } catch (e: RecipeException) {
            OperationResult(false, e.message ?: "添加配方失败")
        } catch (e: Exception) {
            logger.warning("添加配方失败：${e.message ?: e.javaClass.simpleName}")
            OperationResult(false, "添加配方失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun delete(nameInput: String): OperationResult {
        return try {
            val name = RecipeKeys.requireValid(nameInput)
            val key = NamespacedKey(plugin, name)
            val configKey = config.findByNormalizedName(name)
            val wasRegistered = registeredKeys.containsKey(name)
            if (configKey == null && !wasRegistered) {
                return OperationResult(false, "配方 [$name] 不存在；只能删除本插件保存过的配方", name)
            }
            val existingRecipe = Bukkit.getRecipe(key)
            val wasKnownToPlayers = wasRegistered
            hideFromOnlinePlayers(key)
            if (existingRecipe != null && !Bukkit.removeRecipe(key)) {
                if (wasKnownToPlayers) revealToOnlinePlayers(key)
                throw RecipeException("服务端拒绝移除配方 [$name]，配置未改动")
            }
            if (configKey != null && !config.removeRecipe(name)) {
                if (existingRecipe != null) {
                    if (!Bukkit.addRecipe(existingRecipe)) {
                        logger.warning("回滚配方 [$name] 到服务端失败")
                    }
                    if (wasRegistered) {
                        registeredKeys[name] = key
                        revealToOnlinePlayers(key)
                    }
                }
                throw RecipeException("保存配方配置失败，已回滚删除操作")
            }
            registeredKeys.remove(name)
            definitions.remove(name)
            OperationResult(true, "删除配方 [$name] 成功", name)
        } catch (e: RecipeException) {
            OperationResult(false, e.message ?: "删除配方失败")
        } catch (e: Exception) {
            logger.warning("删除配方失败：${e.message ?: e.javaClass.simpleName}")
            OperationResult(false, "删除配方失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun list(): List<RecipeSummary> = definitions.values.map { definition ->
        RecipeSummary(
            name = definition.name,
            type = definition.type,
            productId = definition.productId,
            productName = catalog.displayName(definition.productId, definition.rawProduct),
            amount = definition.amount,
        )
    }

    fun find(nameInput: String): RecipeDefinition? {
        val name = RecipeKeys.normalizeOrNull(nameInput) ?: return null
        return definitions[name]
    }

    fun unregisterAll() {
        for (key in registeredKeys.values) {
            hideFromOnlinePlayers(key)
            try {
                Bukkit.removeRecipe(key)
            } catch (e: Exception) {
                logger.warning("移除配方 ${key.key} 失败：${e.message ?: e.javaClass.simpleName}")
            }
        }
        registeredKeys.clear()
    }

    private fun revealToOnlinePlayers(key: NamespacedKey) {
        for (player in Bukkit.getOnlinePlayers()) {
            try {
                player.discoverRecipe(key)
            } catch (_: Exception) {
                // 配方书同步失败不影响工作台按全局配方表匹配。
            }
        }
    }

    private fun hideFromOnlinePlayers(key: NamespacedKey) {
        for (player in Bukkit.getOnlinePlayers()) {
            try {
                player.undiscoverRecipe(key)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildDefinition(entry: RawRecipeEntry): RecipeDefinition {
        val productId: String
        val productMaterial: org.bukkit.Material
        if (entry.itemId != null) {
            val normalized = catalog.normalizeId(entry.itemId)
            productMaterial = catalog.materialById(normalized)
                ?: throw RecipeException("产物英文 ID [${entry.itemId}] 不存在或不是可合成物品")
            productId = normalized
        } else {
            val rawProduct = entry.rawProduct ?: throw RecipeException("缺少产物名称")
            when (val result = catalog.resolve(rawProduct)) {
                is NameResolution.Found -> {
                    productId = result.materialId
                    productMaterial = catalog.materialById(result.materialId)
                        ?: throw RecipeException("产物 [$rawProduct] 解析到的物品无效")
                }
                is NameResolution.Ambiguous -> throw RecipeException(ambiguousMessage("产物", rawProduct, result.candidates))
                is NameResolution.NotFound -> {
                    if (!catalog.hasLanguage()) {
                        throw PendingLanguageException("产物 [$rawProduct] 需要中文语言数据才能解析")
                    }
                    throw RecipeException("产物 [$rawProduct] 不存在或不是可合成物品")
                }
            }
        }

        val amount = entry.amount ?: 1
        val maxStack = ItemStack(productMaterial).maxStackSize
        if (amount < 1 || amount > maxStack) {
            throw RecipeException("产物数量必须在 1 到 $maxStack 之间（当前 $amount）")
        }
        val layout = when (entry.type) {
            RecipeType.SHAPED -> buildShapedLayoutFromConfig(entry)
            RecipeType.SHAPELESS -> buildShapelessLayoutFromConfig(entry)
        }
        return RecipeDefinition(
            name = entry.name,
            type = entry.type,
            rawStructure = entry.rawStructure,
            rawProduct = entry.rawProduct,
            productId = productId,
            amount = amount,
            layout = layout,
        )
    }

    private fun buildShapedLayoutFromConfig(entry: RawRecipeEntry): RecipeLayout.Shaped {
        val sourceRows = entry.rawStructure?.let { raw ->
            try {
                RecipeParser.parseShaped(raw).rows
            } catch (_: Exception) {
                null
            }
        }
        if (entry.ingredientIds != null) {
            val ids = entry.ingredientIds
            if (ids.size != 9) {
                throw RecipeException("有序配方的 ingredients-id 必须正好有 9 项（当前 ${ids.size} 项）")
            }
            var nonEmpty = 0
            val grid = ArrayList<List<IngredientSlot>>(3)
            for (r in 0..2) {
                val row = ArrayList<IngredientSlot>(3)
                for (c in 0..2) {
                    val index = r * 3 + c
                    val id = ids[index].trim()
                    if (id.isEmpty()) {
                        row.add(IngredientSlot(null, ""))
                    } else {
                        val normalized = catalog.normalizeId(id)
                        if (catalog.materialById(normalized) == null) {
                            throw RecipeException("第 ${r + 1} 行第 ${c + 1} 格的英文 ID [$id] 不存在或不是可合成物品")
                        }
                        nonEmpty++
                        row.add(IngredientSlot(normalized, sourceRows?.get(r)?.get(c)?.trim().orEmpty()))
                    }
                }
                grid.add(row)
            }
            if (nonEmpty == 0) throw RecipeException("配方结构不能全部为空")
            return RecipeLayout.Shaped(grid)
        }

        val raw = entry.rawStructure ?: throw RecipeException("缺少配方结构 recipe")
        val parsed = parseShapedStrict(raw)
        if (parsed.isEmpty) throw RecipeException("配方结构不能全部为空")
        val grid = parsed.rows.mapIndexed { r, row ->
            row.mapIndexed { c, rawName ->
                if (rawName.isBlank()) {
                    IngredientSlot(null, "")
                } else {
                    resolveSlotForLoad(rawName, "第 ${r + 1} 行第 ${c + 1} 格")
                }
            }
        }
        return RecipeLayout.Shaped(grid)
    }

    private fun buildShapelessLayoutFromConfig(entry: RawRecipeEntry): RecipeLayout.Shapeless {
        val sourceNames = entry.rawStructure?.let { raw ->
            try {
                RecipeParser.parseShapeless(raw)
            } catch (_: Exception) {
                null
            }
        }
        if (entry.ingredientIds != null) {
            val ids = entry.ingredientIds
            if (ids.size !in 1..9) {
                throw RecipeException("无序配方的 ingredients-id 必须有 1 到 9 项（当前 ${ids.size} 项）")
            }
            val slots = ids.mapIndexed { index, rawId ->
                val id = rawId.trim()
                if (id.isEmpty()) {
                    throw RecipeException("第 ${index + 1} 个原料的英文 ID 为空")
                }
                val normalized = catalog.normalizeId(id)
                if (catalog.materialById(normalized) == null) {
                    throw RecipeException("第 ${index + 1} 个原料的英文 ID [$id] 不存在或不是可合成物品")
                }
                val source = sourceNames?.getOrNull(index)?.trim().orEmpty()
                IngredientSlot(normalized, source)
            }
            return RecipeLayout.Shapeless(slots)
        }

        val raw = entry.rawStructure ?: throw RecipeException("缺少配方结构 recipe")
        val names = parseShapelessStrict(raw)
        val slots = names.mapIndexed { index, rawName ->
            resolveSlotForLoad(rawName, "第 ${index + 1} 个原料")
        }
        return RecipeLayout.Shapeless(slots)
    }

    private fun buildShapedLayoutForAdd(structure: String): RecipeLayout.Shaped {
        val parsed = parseShapedStrict(structure)
        if (parsed.isEmpty) throw RecipeException("配方结构不能全部为空，至少需要一个原料")
        val grid = parsed.rows.mapIndexed { r, row ->
            row.mapIndexed { c, rawName ->
                if (rawName.isBlank()) {
                    IngredientSlot(null, "")
                } else {
                    IngredientSlot(resolveForAdd(rawName, "第 ${r + 1} 行第 ${c + 1} 格").first, rawName.trim())
                }
            }
        }
        return RecipeLayout.Shaped(grid)
    }

    private fun buildShapelessLayoutForAdd(structure: String): RecipeLayout.Shapeless {
        val names = parseShapelessStrict(structure)
        val slots = names.mapIndexed { index, rawName ->
            IngredientSlot(resolveForAdd(rawName, "第 ${index + 1} 个原料").first, rawName.trim())
        }
        return RecipeLayout.Shapeless(slots)
    }

    private fun parseShapedStrict(raw: String): top.rainydrm.util.ShapedStructure {
        return try {
            RecipeParser.parseShaped(raw)
        } catch (e: Exception) {
            throw RecipeException("配方结构有误：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun parseShapelessStrict(raw: String): List<String> {
        return try {
            RecipeParser.parseShapeless(raw)
        } catch (e: Exception) {
            throw RecipeException("无序配方结构有误：${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun resolveSlotForLoad(rawName: String, location: String): IngredientSlot {
        return when (val result = catalog.resolve(rawName)) {
            is NameResolution.Found -> {
                if (catalog.materialById(result.materialId) == null) {
                    throw RecipeException("$location 的原料 [$rawName] 解析到的物品无效")
                }
                IngredientSlot(result.materialId, rawName.trim())
            }
            is NameResolution.Ambiguous -> throw RecipeException(ambiguousMessage("$location 的原料", rawName, result.candidates))
            is NameResolution.NotFound -> {
                if (!catalog.hasLanguage()) {
                    throw PendingLanguageException("$location 的原料 [$rawName] 需要中文语言数据才能解析")
                }
                throw RecipeException("$location 的原料 [$rawName] 不存在或不是可合成物品")
            }
        }
    }

    private fun resolveForAdd(rawName: String, location: String): Pair<String, org.bukkit.Material> {
        return when (val result = catalog.resolve(rawName)) {
            is NameResolution.Found -> {
                val material = catalog.materialById(result.materialId)
                    ?: throw RecipeException("$location [$rawName] 解析到的物品无效")
                result.materialId to material
            }
            is NameResolution.Ambiguous -> throw RecipeException(ambiguousMessage(location, rawName, result.candidates))
            is NameResolution.NotFound -> {
                val hint = if (!catalog.hasLanguage()) {
                    "（中文语言数据尚未加载，可放入 zh_cn.json 后执行 /rainyrecipe reload）"
                } else {
                    ""
                }
                throw RecipeException("$location [$rawName] 不存在或不是可合成物品$hint")
            }
        }
    }

    private fun ambiguousMessage(location: String, rawName: String, candidates: List<String>): String {
        return "${location} [$rawName] 对应多个物品，无法自动确定；请改用英文 ID 或更具体的别名。候选项：${candidates.joinToString("、")}"
    }

    private fun createBukkitRecipe(definition: RecipeDefinition): org.bukkit.inventory.Recipe {
        val resultMaterial = catalog.materialById(definition.productId)
            ?: throw RecipeException("产物英文 ID [${definition.productId}] 不存在或不是可合成物品")
        val result = ItemStack(resultMaterial, definition.amount)
        val key = NamespacedKey(plugin, definition.name)
        return when (val layout = definition.layout) {
            is RecipeLayout.Shaped -> {
                val grid = layout.grid
                val rows = grid.indices.filter { r -> grid[r].any { it.materialId != null } }
                val cols = (0..2).filter { c -> grid.any { it[c].materialId != null } }
                if (rows.isEmpty() || cols.isEmpty()) throw RecipeException("配方结构不能全部为空")
                val shape = mutableListOf<String>()
                val choices = LinkedHashMap<Char, RecipeChoice.MaterialChoice>()
                for (r in rows) {
                    val rowText = StringBuilder()
                    for (c in cols) {
                        val slot = grid[r][c]
                        if (slot.materialId == null) {
                            rowText.append(' ')
                        } else {
                            val symbol = '1' + (r * 3 + c)
                            val material = catalog.materialById(slot.materialId)
                                ?: throw RecipeException("第 ${r + 1} 行第 ${c + 1} 格的原料无效")
                            rowText.append(symbol)
                            choices[symbol] = RecipeChoice.MaterialChoice(material)
                        }
                    }
                    shape.add(rowText.toString())
                }
                val shaped = ShapedRecipe(key, result)
                shaped.shape(*shape.toTypedArray())
                for ((symbol, choice) in choices) shaped.setIngredient(symbol, choice)
                shaped
            }
            is RecipeLayout.Shapeless -> {
                if (layout.ingredients.isEmpty()) throw RecipeException("无序配方至少需要 1 个原料")
                val shapeless = ShapelessRecipe(key, result)
                for (slot in layout.ingredients) {
                    val id = slot.materialId ?: throw RecipeException("无序配方不能有空原料")
                    val material = catalog.materialById(id) ?: throw RecipeException("原料英文 ID [$id] 无效")
                    shapeless.addIngredient(RecipeChoice.MaterialChoice(material))
                }
                shapeless
            }
        }
    }
}
