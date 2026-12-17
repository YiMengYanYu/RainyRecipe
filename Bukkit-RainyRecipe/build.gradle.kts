plugins {
    kotlin("jvm") version "1.9.23"
    id("java")
    id("com.gradleup.shadow") version "9.6.1"
}

repositories {
    maven {
        url = uri("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }
    mavenCentral()
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.20.1-R0.1-SNAPSHOT")

    testImplementation(kotlin("test"))
    testImplementation("org.spigotmc:spigot-api:1.20.1-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
}

kotlin {
    jvmToolchain(17)
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("file.encoding", "UTF-8")
}

tasks.withType<JavaExec> {
    systemProperty("file.encoding", "UTF-8")
}

tasks.named<ProcessResources>("processResources") {
    // 不依赖 Gradle 守护进程的本地代码页，始终以 UTF-8 处理 plugin.yml 和别名资源。
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.shadowJar {
    archiveBaseName.set("bukkit-RainyRecipe")
    archiveClassifier.set("")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    providers.gradleProperty("shadowOutputDir").orNull?.let { destinationDirectory.set(file(it)) }
    duplicatesStrategy = org.gradle.api.file.DuplicatesStrategy.INCLUDE

    // 单 jar 自带并重定位 Kotlin 标准库，不依赖服务端已有的 Kotlin 版本。
    relocate("kotlin", "top.rainydrm.libs.kotlin")
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

// 可选自动部署：./gradlew :Bukkit-RainyRecipe:deployJar -PdeployDir=D:\server\plugins
tasks.register("deployJar") {
    group = "distribution"
    description = "把 shadowJar 复制到 -PdeployDir 指定的目录"
    dependsOn(tasks.shadowJar)
    doLast {
        val target = providers.gradleProperty("deployDir").orNull
            ?: throw GradleException("请通过 -PdeployDir=<插件目录> 指定部署目录")
        copy {
            from(tasks.shadowJar.get().archiveFile)
            into(target)
        }
        logger.lifecycle("已部署到 $target")
    }
}
