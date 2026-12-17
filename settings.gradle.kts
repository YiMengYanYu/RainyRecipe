plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.5.0"
}
rootProject.name = "RainyRecipe"
include("Bukkit-RainyRecipe")
// 冒烟测试辅助模块只保留在本地，不提交到仓库；本地存在时才纳入构建。
if (file("smoke-helper").isDirectory) {
    include("smoke-helper")
}
