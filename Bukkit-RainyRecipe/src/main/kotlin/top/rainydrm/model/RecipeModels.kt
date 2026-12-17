package top.rainydrm.model

enum class RecipeType(val configName: String) {
    SHAPED("shaped"),
    SHAPELESS("shapeless");

    companion object {
        fun fromConfig(value: String): RecipeType? = entries.firstOrNull { it.configName == value }
    }
}

data class IngredientSlot(
    val materialId: String?,
    val sourceName: String = "",
)

sealed interface RecipeLayout {
    data class Shaped(val grid: List<List<IngredientSlot>>) : RecipeLayout {
        init {
            require(grid.size == 3 && grid.all { it.size == 3 }) { "有序配方布局必须是 3 行 3 格" }
        }
    }

    data class Shapeless(val ingredients: List<IngredientSlot>) : RecipeLayout
}

data class RecipeDefinition(
    val name: String,
    val type: RecipeType,
    val rawStructure: String?,
    val rawProduct: String?,
    val productId: String,
    val amount: Int,
    val layout: RecipeLayout,
) {
    fun ingredientIds(): List<String> = when (layout) {
        is RecipeLayout.Shaped -> layout.grid.flatten().map { it.materialId ?: "" }
        is RecipeLayout.Shapeless -> layout.ingredients.map { it.materialId ?: "" }
    }
}

data class RawRecipeEntry(
    val rawKey: String,
    val name: String,
    val type: RecipeType,
    val rawStructure: String?,
    val rawProduct: String?,
    val itemId: String?,
    val ingredientIds: List<String>?,
    val amount: Int?,
    val hasExplicitType: Boolean,
    val hasExplicitAmount: Boolean,
) {
    val isFullyResolved: Boolean
        get() = itemId != null && ingredientIds != null && hasExplicitType && hasExplicitAmount
}

data class ConfigProblem(val name: String, val reason: String)

data class ConfigReadResult(
    val entries: List<RawRecipeEntry>,
    val problems: List<ConfigProblem>,
)
