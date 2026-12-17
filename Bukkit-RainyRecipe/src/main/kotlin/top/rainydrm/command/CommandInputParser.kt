package top.rainydrm.command

import top.rainydrm.util.RecipeException
import top.rainydrm.util.RecipeKeys
import top.rainydrm.util.RecipeParser

data class AddCommandRequest(
    val name: String,
    val structure: String,
    val product: String,
    val amount: Int?,
)

/**
 * 把 Bukkit 已经按空格切开的参数重新拼起来，再按 `{...}` 截出结构。
 * 因此 `{ [皮革, 下界合金锭, 皮革], ... }` 里出现多少空格都不影响解析。
 */
object CommandInputParser {
    private val INTEGER = Regex("^[+-]?\\d+$")

    /** tokens 为子命令之后的所有参数。 */
    fun parseAdd(tokens: List<String>): AddCommandRequest {
        if (tokens.size < 3) {
            throw RecipeException(
                when (tokens.size) {
                    0 -> "参数不足：缺少配方名称、配方结构和产物名称"
                    1 -> "参数不足：缺少配方结构和产物名称"
                    else -> "参数不足：缺少产物名称"
                }
            )
        }
        val name = RecipeKeys.requireValid(tokens[0])
        val rest = RecipeParser.normalizeSymbols(tokens.drop(1).joinToString(" ")).trim()
        if (rest.isEmpty()) {
            throw RecipeException("缺少配方结构")
        }
        val open = rest.indexOf('{')
        if (open < 0) {
            throw RecipeException("缺少配方结构：结构必须用 { } 包裹")
        }
        if (rest.substring(0, open).isNotBlank()) {
            throw RecipeException("配方名称后、结构前存在多余内容：${rest.substring(0, open).trim().take(20)}")
        }

        var depth = 0
        var close = -1
        for (i in open until rest.length) {
            when (rest[i]) {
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
            throw RecipeException("配方结构缺少右花括号 }")
        }
        val structure = rest.substring(open, close + 1)
        val tail = rest.substring(close + 1).trim()
        if (tail.isEmpty()) {
            throw RecipeException("缺少产物名称")
        }
        if (tail.any { it == '{' || it == '}' }) {
            throw RecipeException("配方结构后存在多余花括号")
        }

        val pieces = tail.split(Regex("\\s+"))
        var amountText: String? = null
        var productTokens = pieces
        if (pieces.size >= 2 && INTEGER.matches(pieces.last())) {
            amountText = pieces.last()
            productTokens = pieces.dropLast(1)
        }
        val product = productTokens.joinToString(" ").trim()
        if (product.isEmpty()) {
            throw RecipeException("缺少产物名称")
        }
        val amount = if (amountText == null) {
            null
        } else {
            amountText.toIntOrNull() ?: throw RecipeException("数量超出整数范围：$amountText")
        }
        return AddCommandRequest(name, structure, product, amount)
    }
}
