package top.rainydrm.util

open class RecipeException(message: String) : RuntimeException(message)

class RecipeParseException(message: String) : RecipeException(message)

/** 旧配置使用中文名，而语言数据还没准备好；这不是坏配置，不应删除。 */
class PendingLanguageException(message: String) : RecipeException(message)
