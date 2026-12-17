package top.rainydrm.util

data class ShapedStructure(val rows: List<List<String>>) {
    init {
        require(rows.size == 3 && rows.all { it.size == 3 }) { "有序配方必须是 3 行 3 格" }
    }

    val isEmpty: Boolean
        get() = rows.all { row -> row.all { it.isBlank() } }

    /** 裁掉外围空行空列；全空返回 null。 */
    fun trimmedOrNull(): List<List<String>>? {
        val nonEmptyRows = rows.indices.filter { r -> rows[r].any { it.isNotBlank() } }
        val nonEmptyCols = (0..2).filter { c -> rows.any { it[c].isNotBlank() } }
        if (nonEmptyRows.isEmpty() || nonEmptyCols.isEmpty()) return null
        return nonEmptyRows.map { r ->
            nonEmptyCols.map { c -> rows[r][c] }
        }
    }
}

/**
 * 严格的结构解析器：
 *  - 有序结构正好 3 行、每行正好 3 格；
 *  - 空单元格直接写空字符串（如 [,,]）；
 *  - 兼容全角逗号/方括号/花括号；
 *  - 报错定位到第几行第几格。
 */
object RecipeParser {
    private val SYMBOLS = mapOf(
        '，' to ',',
        '【' to '[',
        '】' to ']',
        '［' to '[',
        '］' to ']',
        '｛' to '{',
        '｝' to '}',
    )

    fun normalizeSymbols(text: String): String = buildString(text.length) {
        for (ch in text) append(SYMBOLS[ch] ?: ch)
    }

    fun parseShaped(input: String): ShapedStructure {
        val text = normalizeSymbols(input).trim()
        if (text.isEmpty()) {
            throw RecipeParseException("配方结构不能为空")
        }
        if (text[0] != '{') {
            throw RecipeParseException("配方结构必须以 { 开头")
        }

        val rows = mutableListOf<List<String>>()
        var i = 1

        fun skipWhitespace() {
            while (i < text.length && text[i].isWhitespace()) i++
        }

        fun fail(message: String): Nothing = throw RecipeParseException(message)

        skipWhitespace()
        while (true) {
            if (rows.size >= 3) {
                when {
                    i >= text.length -> fail("配方结构缺少右花括号 }")
                    text[i] == '}' -> {
                        i++
                        skipWhitespace()
                        if (i != text.length) {
                            fail("配方结构末尾有多余内容：${text.substring(i).take(20)}")
                        }
                        break
                    }
                    text[i] == ',' -> {
                        i++
                        skipWhitespace()
                        if (i < text.length && text[i] == '[') {
                            fail("配方结构只能有 3 行，第 4 行多余")
                        }
                        fail("第 3 行后多余逗号，应为 }")
                    }
                    text[i] == '[' -> fail("配方结构只能有 3 行，第 4 行多余")
                    else -> fail("第 3 行后应为右花括号 }，但遇到了 [${text[i]}]")
                }
            }

            val rowNo = rows.size + 1
            when {
                i >= text.length -> fail("缺少第 $rowNo 行：配方结构应正好包含 3 行")
                text[i] == '}' -> fail("缺少第 $rowNo 行：配方结构应正好包含 3 行")
                text[i] == ',' -> fail("第 $rowNo 行前有多余逗号")
                text[i] != '[' -> fail("第 $rowNo 行缺少左方括号 [")
            }
            i++
            val cells = mutableListOf<String>()
            while (true) {
                val cellNo = cells.size + 1
                val cell = StringBuilder()
                while (i < text.length && text[i] != ',' && text[i] != ']') {
                    val ch = text[i]
                    if (ch == '}') {
                        fail("第 $rowNo 行第 $cellNo 格后缺少右方括号 ]")
                    }
                    if (ch == '[' || ch == '{') {
                        fail("第 $rowNo 行第 $cellNo 格含有非法括号 [$ch]")
                    }
                    cell.append(ch)
                    i++
                }
                if (i >= text.length) {
                    fail("第 $rowNo 行第 $cellNo 格后缺少右方括号 ] 或逗号")
                }
                cells.add(cell.toString().trim())
                if (cells.size > 3) {
                    fail("第 $rowNo 行第 4 格多余：每行只能有 3 格")
                }
                if (text[i] == ']') {
                    i++
                    if (cells.size < 3) {
                        fail("第 $rowNo 行第 ${cells.size + 1} 格：每行必须正好有 3 格")
                    }
                    rows.add(cells)
                    break
                }
                // text[i] == ','
                if (cells.size == 3) {
                    var j = i + 1
                    while (j < text.length && text[j].isWhitespace()) j++
                    if (j < text.length && text[j] == '[') {
                        fail("第 $rowNo 行缺少右方括号 ]")
                    }
                    fail("第 $rowNo 行第 4 格多余：每行只能有 3 格（或缺少右方括号 ]）")
                }
                i++
            }
            skipWhitespace()
            if (i >= text.length) {
                if (rows.size < 3) fail("缺少第 ${rows.size + 1} 行：配方结构应正好包含 3 行")
                fail("配方结构缺少右花括号 }")
            }
            when (text[i]) {
                ',' -> {
                    i++
                    skipWhitespace()
                }
                '}' -> {
                    i++
                    skipWhitespace()
                    if (rows.size != 3) {
                        fail("缺少第 ${rows.size + 1} 行：配方结构应正好包含 3 行")
                    }
                    if (i != text.length) {
                        fail("配方结构末尾有多余内容：${text.substring(i).take(20)}")
                    }
                    break
                }
                '[' -> fail("第 $rowNo 行后缺少逗号")
                '{' -> fail("配方结构含有嵌套花括号")
                else -> fail("第 $rowNo 行后应为逗号或右花括号 }")
            }
        }
        return ShapedStructure(rows)
    }

    fun parseShapeless(input: String): List<String> {
        val text = normalizeSymbols(input).trim()
        if (text.isEmpty()) {
            throw RecipeParseException("无序配方结构不能为空")
        }
        if (text[0] != '{') {
            throw RecipeParseException("无序配方结构必须以 { 开头")
        }
        if (text.last() != '}') {
            throw RecipeParseException("无序配方结构必须以 } 结尾（后面不能有多余内容）")
        }
        val inner = text.substring(1, text.length - 1)
        if (inner.any { it == '{' || it == '}' || it == '[' || it == ']' }) {
            throw RecipeParseException("无序配方结构中不能包含方括号或嵌套花括号")
        }
        if (inner.isBlank()) {
            throw RecipeParseException("无序配方至少需要 1 个原料")
        }
        val parts = inner.split(',')
        if (parts.size > 9) {
            throw RecipeParseException("无序配方最多只能有 9 个原料，当前有 ${parts.size} 个")
        }
        return parts.mapIndexed { index, raw ->
            val value = raw.trim()
            if (value.isEmpty()) {
                throw RecipeParseException("第 ${index + 1} 个原料为空：无序配方不能有空位置")
            }
            value
        }
    }
}
