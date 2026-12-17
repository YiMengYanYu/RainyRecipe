package top.rainydrm.util

open class RecipeException(message: String) : RuntimeException(message)

class RecipeParseException(message: String) : RecipeException(message)
