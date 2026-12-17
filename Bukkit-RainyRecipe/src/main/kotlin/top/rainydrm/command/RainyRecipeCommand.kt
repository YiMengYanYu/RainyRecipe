package top.rainydrm.command

import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.plugin.java.JavaPlugin
import top.rainydrm.config.RecipeConfig
import top.rainydrm.lang.MaterialCatalog
import top.rainydrm.model.RecipeDefinition
import top.rainydrm.model.RecipeLayout
import top.rainydrm.model.RecipeType
import top.rainydrm.recipe.RecipeService
import top.rainydrm.util.RecipeException
import top.rainydrm.util.RecipeKeys
import top.rainydrm.util.RecipeParser
import java.util.Locale

class RainyRecipeCommand(
    private val plugin: JavaPlugin,
    private val recipeService: RecipeService,
    private val catalog: MaterialCatalog,
    private val config: RecipeConfig,
    private val reloadAction: (CommandSender) -> Unit,
) : TabExecutor {
    private val subcommands = linkedMapOf(
        "add" to "RainyRecipe.add",
        "addshapeless" to "RainyRecipe.addshapeless",
        "delete" to "RainyRecipe.delete",
        "list" to "RainyRecipe.list",
        "info" to "RainyRecipe.info",
        "reload" to "RainyRecipe.reload",
        "help" to null,
    )

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (args.isEmpty()) {
            sendHelp(sender)
            return true
        }
        when (args[0].lowercase(Locale.ROOT)) {
            "add" -> handleAdd(sender, args, shapeless = false)
            "addshapeless" -> handleAdd(sender, args, shapeless = true)
            "delete" -> handleDelete(sender, args)
            "list" -> handleList(sender, args)
            "info" -> handleInfo(sender, args)
            "reload" -> handleReload(sender, args)
            "help" -> sendHelp(sender)
            else -> {
                send(sender, "未知子命令 [${args[0]}]，已显示帮助。")
                sendHelp(sender)
            }
        }
        return true
    }

    private fun handleAdd(sender: CommandSender, args: Array<out String>, shapeless: Boolean) {
        val permission = if (shapeless) "RainyRecipe.addshapeless" else "RainyRecipe.add"
        if (!requirePermission(sender, permission)) return
        val usage = if (shapeless) USAGE_ADD_SHAPELESS else USAGE_ADD
        val request = try {
            CommandInputParser.parseAdd(args.drop(1))
        } catch (e: RecipeException) {
            sendErrorWithUsage(sender, e.message ?: "参数错误", usage)
            return
        }
        val type = if (shapeless) RecipeType.SHAPELESS else RecipeType.SHAPED
        val result = recipeService.add(request.name, type, request.structure, request.product, request.amount)
        if (result.success) {
            send(sender, result.message)
        } else {
            sendErrorWithUsage(sender, result.message, usage)
        }
    }

    private fun handleDelete(sender: CommandSender, args: Array<out String>) {
        if (!requirePermission(sender, "RainyRecipe.delete")) return
        if (args.size != 2) {
            sendErrorWithUsage(sender, "参数数量不正确", USAGE_DELETE)
            return
        }
        val result = recipeService.delete(args[1])
        if (result.success) send(sender, result.message) else sendErrorWithUsage(sender, result.message, USAGE_DELETE)
    }

    private fun handleList(sender: CommandSender, args: Array<out String>) {
        if (!requirePermission(sender, "RainyRecipe.list")) return
        if (args.size > 2) {
            sendErrorWithUsage(sender, "参数数量不正确", USAGE_LIST)
            return
        }
        val page = if (args.size == 2) {
            args[1].toIntOrNull() ?: run {
                sendErrorWithUsage(sender, "页码必须是大于 0 的整数", USAGE_LIST)
                return
            }
        } else {
            1
        }
        if (page < 1) {
            sendErrorWithUsage(sender, "页码必须是大于 0 的整数", USAGE_LIST)
            return
        }
        val recipes = recipeService.list().sortedBy { it.name }
        if (recipes.isEmpty()) {
            send(sender, "当前没有已加载的配方。")
            return
        }
        val totalPages = (recipes.size + PAGE_SIZE - 1) / PAGE_SIZE
        if (page > totalPages) {
            send(sender, "页码超出范围：当前共 ${recipes.size} 个配方，共 $totalPages 页。")
            return
        }
        send(sender, "配方列表（第 $page/$totalPages 页，共 ${recipes.size} 条）")
        val from = (page - 1) * PAGE_SIZE
        val to = minOf(from + PAGE_SIZE, recipes.size)
        for (index in from until to) {
            val item = recipes[index]
            val typeText = if (item.type == RecipeType.SHAPED) "有序" else "无序"
            send(sender, "${index + 1}. ${item.name} -> ${item.productName} ×${item.amount}（${item.productId}，$typeText）")
        }
        if (page < totalPages) {
            send(sender, "下一页：/rainyrecipe list ${page + 1}")
        }
    }

    private fun handleInfo(sender: CommandSender, args: Array<out String>) {
        if (!requirePermission(sender, "RainyRecipe.info")) return
        if (args.size != 2) {
            sendErrorWithUsage(sender, "参数数量不正确", USAGE_INFO)
            return
        }
        val definition = recipeService.find(args[1])
        if (definition == null) {
            val normalized = RecipeKeys.normalizeOrNull(args[1])
            if (normalized != null && config.hasRecipe(normalized)) {
                sendErrorWithUsage(
                    sender,
                    "配方 [$normalized] 尚未加载完成（可能正在等待语言数据或配置有误，请查看控制台日志或执行 /rainyrecipe reload）",
                    USAGE_INFO,
                )
            } else {
                sendErrorWithUsage(sender, "配方 [${args[1]}] 不存在", USAGE_INFO)
            }
            return
        }
        sendRecipeInfo(sender, definition)
    }

    private fun sendRecipeInfo(sender: CommandSender, definition: RecipeDefinition) {
        send(sender, "配方 [${definition.name}]")
        val typeText = if (definition.type == RecipeType.SHAPED) "有序合成" else "无序合成"
        val productName = catalog.displayName(definition.productId, definition.rawProduct)
        send(sender, "类型：$typeText；产物：$productName ×${definition.amount}（${definition.productId}）")
        when (val layout = definition.layout) {
            is RecipeLayout.Shaped -> {
                for (r in 0..2) {
                    val line = (0..2).joinToString(" | ") { c ->
                        val slot = layout.grid[r][c]
                        if (slot.materialId == null) "空" else catalog.displayName(slot.materialId, slot.sourceName)
                    }
                    send(sender, "第 ${r + 1} 行：$line")
                }
            }
            is RecipeLayout.Shapeless -> {
                val ingredients = layout.ingredients.joinToString("、") { slot ->
                    catalog.displayName(slot.materialId.orEmpty(), slot.sourceName)
                }
                send(sender, "原料（${layout.ingredients.size} 个）：$ingredients")
            }
        }
    }

    private fun handleReload(sender: CommandSender, args: Array<out String>) {
        if (!requirePermission(sender, "RainyRecipe.reload")) return
        if (args.size != 1) {
            sendErrorWithUsage(sender, "reload 不接受额外参数", USAGE_RELOAD)
            return
        }
        reloadAction(sender)
    }

    private fun sendHelp(sender: CommandSender) {
        send(sender, "RainyRecipe 帮助（命令别名 /rr）")
        send(sender, USAGE_ADD)
        send(sender, USAGE_ADD_SHAPELESS)
        send(sender, USAGE_DELETE)
        send(sender, USAGE_LIST)
        send(sender, USAGE_INFO)
        send(sender, USAGE_RELOAD)
        send(sender, USAGE_HELP)
        send(sender, "提示：/info 与 /list 的名称均为中文显示；配方结构与产物允许使用全角逗号和【】｛｝。")
    }

    private fun requirePermission(sender: CommandSender, permission: String): Boolean {
        if (sender.hasPermission(permission)) return true
        send(sender, "你没有权限执行该命令（需要权限 $permission）")
        return false
    }

    private fun send(sender: CommandSender, message: String) {
        sender.sendMessage("$PREFIX$message")
    }

    private fun sendErrorWithUsage(sender: CommandSender, message: String, usage: String) {
        send(sender, "错误：$message")
        send(sender, "用法：$usage")
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        alias: String,
        args: Array<out String>,
    ): MutableList<String> {
        val result = mutableListOf<String>()
        if (args.isEmpty() || args.size == 1) {
            val prefix = args.firstOrNull().orEmpty().lowercase(Locale.ROOT)
            for ((sub, permission) in subcommands) {
                if ((permission == null || sender.hasPermission(permission)) && sub.startsWith(prefix)) {
                    result.add(sub)
                }
            }
            return result
        }

        val sub = args[0].lowercase(Locale.ROOT)
        when (sub) {
            "add", "addshapeless" -> {
                val permission = if (sub == "add") "RainyRecipe.add" else "RainyRecipe.addshapeless"
                if (sender.hasPermission(permission)) {
                    completeAddArguments(args, result)
                }
            }
            "delete", "info" -> {
                val permission = if (sub == "delete") "RainyRecipe.delete" else "RainyRecipe.info"
                if (sender.hasPermission(permission) && args.size == 2) {
                    val prefix = args[1]
                    recipeService.list().map { it.name }.sorted()
                        .filter { it.startsWith(prefix, ignoreCase = true) }
                        .forEach { result.add(it) }
                }
            }
            "list" -> {
                if (sender.hasPermission("RainyRecipe.list") && args.size == 2) {
                    val count = recipeService.list().size
                    val pages = maxOf(1, (count + PAGE_SIZE - 1) / PAGE_SIZE)
                    for (page in 1..pages) {
                        if (page.toString().startsWith(args[1])) result.add(page.toString())
                    }
                }
            }
        }
        return result
    }

    /**
     * 结构可能因为空格被 Bukkit 拆成多个 args，所以这里重新拼接 args[2..]：
     *  - 还在 { ... } 内部：补全最后一个分隔符之后的原料名，并保留该参数前面的结构片段；
     *  - 结构已经闭合：补全产物名。
     */
    private fun completeAddArguments(args: Array<out String>, result: MutableList<String>) {
        if (args.size < 3) return
        val joined = args.drop(2).joinToString(" ")
        val normalized = RecipeParser.normalizeSymbols(joined)
        val open = normalized.indexOf('{')
        if (open < 0) return
        var depth = 0
        var close = -1
        for (i in open until normalized.length) {
            when (normalized[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        close = i
                        break
                    }
                }
            }
        }
        if (close < 0) {
            // 光标还在结构内部
            val lastArg = args.last()
            val delimiters = charArrayOf('[', ']', '{', '}', ',', '，', '【', '】', '｛', '｝')
            var lastDelimiter = -1
            for (i in lastArg.indices) {
                if (lastArg[i] in delimiters) lastDelimiter = i
            }
            val prefixPart = lastArg.substring(0, lastDelimiter + 1)
            val token = lastArg.substring(lastDelimiter + 1)
            for (name in catalog.completionNames(token)) {
                result.add(prefixPart + name)
            }
            return
        }

        // 结构已经闭合，当前位置在产物或数量区域
        val lastArg = args.last()
        val tail = normalized.substring(close + 1).trim()
        if (lastArg.isEmpty()) {
            // 刚输入空格：若结构后还没有产物则补全产物；若产物已存在则是数量位置，不提示。
            if (tail.isEmpty()) {
                result.addAll(catalog.completionNames(""))
            }
            return
        }
        if (tail.contains(' ')) {
            // 产物已经输入完（或自定义别名含空格），无法可靠替换整个产物，不提示。
            return
        }
        if (tail.all { it.isDigit() } && tail.isNotEmpty()) return
        if (tail.isNotEmpty()) {
            result.addAll(catalog.completionNames(tail))
        }
    }

    companion object {
        const val PREFIX = "[RainyRecipe] "
        private const val PAGE_SIZE = 8

        const val USAGE_ADD =
            "/rainyrecipe add <名称> <{[原料,原料,原料],[原料,原料,原料],[原料,原料,原料]}> <产物> [数量] 例：/rainyrecipe add qiaochi {[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]} 鞘翅 1"
        const val USAGE_ADD_SHAPELESS =
            "/rainyrecipe addshapeless <名称> <{原料1,原料2,...}> <产物> [数量] 例：/rainyrecipe addshapeless sticks {白桦木板,白桦木板} 木棍 4"
        const val USAGE_DELETE = "/rainyrecipe delete <名称> 例：/rainyrecipe delete qiaochi"
        const val USAGE_LIST = "/rainyrecipe list [页码] 例：/rainyrecipe list 1"
        const val USAGE_INFO = "/rainyrecipe info <名称> 例：/rainyrecipe info qiaochi"
        const val USAGE_RELOAD = "/rainyrecipe reload 例：/rainyrecipe reload"
        const val USAGE_HELP = "/rainyrecipe help 例：/rainyrecipe help"
    }
}
