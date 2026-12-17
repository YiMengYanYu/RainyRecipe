# RainyRecipe

RainyRecipe 是一个用 Kotlin 编写的 Bukkit 自定义合成配方插件。它支持通过游戏内命令或控制台命令配置有序/无序合成配方，面向 **Minecraft 1.20.1 及以上版本**，发布一个通用 jar。

## 功能概览

- 原语法保持可用：`/rainyrecipe add <名称> <结构> <产物> [数量]`。
- 兼容旧版 `recipe.yml`（`recipes.<名称>.recipe` / `.item`），加载后自动补写英文 ID。
- 中文名不再来自硬编码的 1400 行物品表，而是来自内置的官方全版本合并语言包，**运行时完全离线、不发起任何网络请求**。
- 保留旧版全部有效中文物品名；锻造模板、音乐唱片、旗帜图案等官方重名物品由内置别名区分。
- 支持数量、无序合成、删除、分页列表、详情、重载、帮助。
- 控制台可执行全部命令；支持 Tab 补全；增删后在线玩家立即生效。
- 单个 jar 内置并重定位 Kotlin 标准库，不依赖服务端已有的 Kotlin 插件。

## 环境与构建

- Minecraft 服务端：Spigot/Paper 1.20.1+（1.26.x 服务端需要 Java 25 运行，插件字节码目标仍是 Java 17）。
- 构建 JDK：17 或更高；Gradle Wrapper 为 9.6.1。
- 构建插件：

```bash
./gradlew :Bukkit-RainyRecipe:build
```

产物位于 `Bukkit-RainyRecipe/build/libs/bukkit-RainyRecipe-1.1.0.jar`，单个 jar 直接放入服务端 `plugins/` 即可。

可选自动部署（不会写死任何人的服务器目录）：

```bash
./gradlew :Bukkit-RainyRecipe:deployJar -PdeployDir=/path/to/server/plugins
```

Windows 示例：`.\gradlew.bat :Bukkit-RainyRecipe:deployJar "-PdeployDir=D:\server\plugins"`。

## 命令

命令别名：`/rainyrecipe` 与 `/rr`。方括号 `[ ]` 表示可选参数；尖括号 `< >` 表示必填参数。

| 命令 | 说明 | 权限（默认 OP） |
|---|---|---|
| `add <名称> <结构> <产物> [数量]` | 添加有序配方，数量默认 1，范围 1～产物最大堆叠数 | `RainyRecipe.add` |
| `addshapeless <名称> <{原料,原料,...}> <产物> [数量]` | 添加无序配方，1～9 个原料，数量同样受限 | `RainyRecipe.addshapeless` |
| `delete <名称>` | 同时删除服务端配方与配置；只能删除本插件保存的配方 | `RainyRecipe.delete` |
| `list [页码]` | 分页显示已加载配方的名称、产物和数量，每页 8 条 | `RainyRecipe.list` |
| `info <名称>` | 显示 3×3 结构和产物（无序配方显示原料列表），名称用中文 | `RainyRecipe.info` |
| `reload` | 重读用户别名、内置语言包和可选的手动 `zh_cn.json`，先移除本插件配方再重新加载配置并报告数量 | `RainyRecipe.reload` |
| `help` | 列出全部用法与示例；`/rr` 不带参数或未知子命令也会显示帮助 | 无 |

权限 `RainyRecipe.*` 默认给 OP，并已把上述子命令权限挂到其下。控制台拥有全部权限。

### 配方名称

名称只允许 `[a-z0-9_-]`；输入会自动转成小写。不允许点号（YAML 会把它当成层级，旧版本重启后读不回）、斜杠和空格。旧配置里带点号的嵌套条目会被识别并在日志/重载报告里明确提示，不会被静默忽略或删除。

### 配方结构

有序结构用花括号包住正好 3 行，每行正好 3 格；空格子留空：

```text
{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}
```

等价于：

| 皮革 | 下界合金锭 | 皮革 |
|---|---|---|
| 幻翼膜 |  | 幻翼膜 |
| 幻翼膜 |  | 幻翼膜 |

- 括号、逗号前后的空格会被忽略；也兼容全角 `，【】｛｝`。
- 外围空行、空列会被裁掉，所以下面这个 3×3 输入实际注册为 2×2 配方，可以在背包 2×2 合成格合成：

```text
{[,,],[白桦木板,白桦木板,],[白桦木板,白桦木板,]}
```

- 全空结构会被拒绝；格式错误会定位到第几行第几格，例如“配方结构有误：缺少第 3 行”或“第 2 行第 3 格：每行必须正好有 3 格”。

### 示例

README 中原来的鞘翅例子（把错别字“下届合金锭”修正为“下界合金锭”）：

```text
/rainyrecipe add qiaochi {[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]} 鞘翅
```

带空格/全角符号的结构：

```text
/rainyrecipe add qiaochi2 ｛【皮革，下界合金锭，皮革】，【幻翼膜，，幻翼膜】，【幻翼膜，，幻翼膜】｝ 鞘翅 1
```

带数量（2 个钻石）：

```text
/rainyrecipe add double_diamond {[钻石,钻石,钻石],[钻石,,钻石],[钻石,钻石,钻石]} 钻石 2
```

无序合成（4 根木棍，可放在任意顺序的格子里）：

```text
/rainyrecipe addshapeless sticks {白桦木板,白桦木板} 木棍 4
```

其他：

```text
/rainyrecipe list 1
/rainyrecipe info qiaochi
/rainyrecipe delete qiaochi
/rainyrecipe reload
```

## 名称查找与中文数据

名称查找顺序固定为：

1. 用户自定义别名（`plugins/RainyRecipe/aliases.yml`）
2. 内置旧名称兼容别名（`aliases_zh.yml`，仅 58 条；随插件打包）
3. Mojang 官方中文译名（`item.minecraft.*` / `block.minecraft.*`）
4. 英文 ID（`diamond`、`minecraft:diamond`，不区分大小写）

只接受 `Material.isItem` 且非 `AIR` 的物品，不能作为物品的方块常量（墙上告示牌、作物茎、盆栽、传送门等）会被拒绝并给出明确提示。

### 内置全版本语言包（完全离线）

- 插件 jar 内置 `lang/zh_cn_versions.json.gz`：由 Mojang 官方 `zh_cn.json` 的 **1.20.1 及以上全部正式版**（当前包含 1.20.1～26.4 共 24 个版本标记）合并而来，只保留 `item.minecraft.*` / `block.minecraft.*` 译名。
- **省空间的结构**：所有版本共用的译名只存一份 `base`；`versions` 给出各版本标记；`overrides` 只保存某版本相对上一版本新增、修改或删除（`null`）的键。当前从 Mojang 获取到的 24 个版本译名一致，因此完整语言包压缩后仅约 26 KB，jar 体积几乎不增加。
- **按版本选择**：启动时从 `Bukkit.getBukkitVersion()` 提取 Minecraft 版本（兼容 Paper 26.x 的 `26.1.1.build.29-R0.1-SNAPSHOT` 形式），选取不高于该版本的最新标记并应用对应增量，再结合当前服务端有效物品构建名称索引。
- **零网络依赖**：启动和 `/rainyrecipe reload` 全程只读插件内置资源（以及可选的手动文件），不会访问 Mojang、PaperMC 或任何外部地址；网络差的服务器也能立即使用全部中文名。
- **可选手动覆盖**：管理员仍可把自定义/修正的 `zh_cn.json` 放到 `plugins/RainyRecipe/zh_cn.json`，执行 `/rainyrecipe reload` 后其中的 `item.minecraft.*` / `block.minecraft.*` 会覆盖内置译名；文件损坏时记录警告并继续使用内置包。
- 比内置版本更新的服务端会沿用最新标记的数据，新物品可继续使用英文 ID 或 `aliases.yml` 自定义别名；旧配置全部缺失语言译名的可能性已消除，坏条目解析失败即为真实配置问题。

### 别名文件

`plugins/RainyRecipe/aliases.yml` 会在首次启动时生成，格式：

```yaml
aliases:
  我的钻石: diamond
  海龟壳: turtle_helmet
  # 也可以按优先级给出多个候选项，插件会选当前服务端存在的第一个：
  锁链: [iron_chain, chain]
```

修改后执行 `/rainyrecipe reload`。用户别名优先级最高。

官方译名本身对应多个有效物品时会报歧义并列出候选项，不会随便选一个。例如 `音乐唱片`、`锻造模板`、`旗帜图案` 应改用旧版具体别名（如 `C418-11`、`幽静盔甲纹饰`、`苦力怕盾徽`）、自定义别名或英文 ID。

`aliases_zh.yml` 由 `tools/generate_aliases.py` 对比旧版映射表与官方译名生成，只包含 58 条不一致或官方重名/改名的条目；完整的旧名称兼容审计见 `docs/alias-audit.md`。

## recipe.yml

数据目录为 `plugins/RainyRecipe/`，读写入口始终是 `plugins/RainyRecipe/recipe.yml`（Windows/Linux 一致）。保存采用同目录临时文件 + 原子替换；添加配方时先注册服务端配方，保存失败会移除注册并提示；删除失败会回滚。

旧配置无需修改可直接加载：

```yaml
recipes:
  qiaochi:
    recipe: '{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}'
    item: 鞘翅
```

加载成功后会自动保留原 `recipe`、`item` 中文字段，并补写英文 ID 等字段：

```yaml
recipes:
  qiaochi:
    type: shaped
    recipe: '{[皮革,下界合金锭,皮革],[幻翼膜,,幻翼膜],[幻翼膜,,幻翼膜]}'
    ingredients-id:
    - leather
    - netherite_ingot
    - leather
    - ''
    - ''
    - ''
    - phantom_membrane
    - ''
    - phantom_membrane
    item: 鞘翅
    item-id: elytra
    amount: 1
```

无序配方使用 `type: shapeless` 和 1～9 项 `ingredients-id`。加载时优先使用 `item-id` 与 `ingredients-id`，所以已保存的配方重启后不依赖语言文件。

单条坏配置只影响自己：日志会记录名称和原因并跳过，其余配方照常加载；坏条目不会被删除，便于管理员修复。Linux 旧版曾把配置写到 `plugins/RainyRecipe\recipe.yml`（文件名带反斜杠），启动时会合并到正常的 `recipe.yml` 并备份主文件/旧文件到 `plugins/RainyRecipe/backups/`，确认合并成功后才移除旧文件。

## 开发者说明

### 单元测试

```bash
./gradlew test
```

覆盖严格结构解析（空格、全角、缺行、多行、缺格/多格、全空、裁剪）、无序结构、配方名称校验、添加命令参数解析、配置持久化/回滚/旧路径迁移/坏条目/自动补写 ID、名称解析优先级与重名候选、旧别名资源可解析性、内置语言包版本标记与增量选择、实际内置资源可解析全部常用配方名称、手动 `zh_cn.json` 覆盖。

> 说明：Gradle 9.6.1 需要 Java 17+ 运行。若机器没有 JDK 17，可设置 `JAVA_HOME`/`JDK17`，或让 Gradle 通过 Foojay 自动下载 toolchain。`gradle.properties` 不再强制给 Gradle 守护进程设置 UTF-8，这样含中文的 Windows 项目路径下测试 worker 的 `@argfile` 编码与服务端 launcher 一致；源码和资源过滤仍显式按 UTF-8 处理。

### 服务端冒烟测试

冒烟测试使用的辅助校验插件、驱动脚本、临时服务端缓存和测试结果只保存在本地，已加入 `.gitignore`，**不随本仓库提交**。本地运行时需要 Java 17（1.20.1～1.20.4）、Java 21（1.20.5～1.21.11）或 Java 25（26.x）；辅助校验插件是独立 Gradle 模块，不参与正式插件打包。`settings.gradle.kts` 只有在本地存在该模块目录时才会纳入构建。

### 旧映射表与别名再生成

旧 `MaterialMap.kt` 已从生产代码删除，只在 git 历史（提交 `4cf081c`）和审计报告中保留。需要重新生成别名时：

```bash
python tools/fetch_mojang_lang.py 1.20.1
python tools/generate_aliases.py
```

`generate_aliases.py` 需要 `.tools/api/items-1.20.4.txt`（Spigot API 1.20.4 中 `Material.isItem && != AIR` 的常量列表）；该文件是开发期审计输入，不参与插件运行。脚本报告旧表名称数、有效物品名数、官方译名覆盖数、别名数和被移除的非物品数，并写入 `docs/alias-audit.md`。

### 重新生成内置语言包

```bash
python tools/build_bundled_lang.py
```

脚本会获取 Mojang 版本清单中 1.20.1 及以上的全部正式版，逐个下载/校验 `zh_cn.json`（缓存于 `.tools/lang/`），按版本标记合并去重后生成 `Bukkit-RainyRecipe/src/main/resources/lang/zh_cn_versions.json.gz`，并打印版本数、不同官方文件数、基础译名数、增量版本数及压缩前后大小。

## 目录结构

```text
Bukkit-RainyRecipe/          正式插件（Kotlin）
tools/                       语言包构建、别名生成与审计脚本
docs/                        改动清单、别名审计
```

## 测试结果与未测项

- 单元测试：`./gradlew test`，**36 个测试全部通过**（Gradle 9.6.1 / JDK 17，Windows），包含内置语言包的版本标记/增量选择、实际内置资源离线解析名称、手动 `zh_cn.json` 覆盖测试。
- 内置语言包：24 个正式版标记（1.20.1～26.4）、2807 条基础译名，gzip 资源 25,622 字节；Paper 1.20.1 与 26.4 启动日志确认使用“内置合并语言包”，分别解析出 1254 / 1685 个当前服务端可用物品中文名，运行时不访问外部网络。
- 本地服务端冒烟：使用内置语言包的新 jar 全量重跑，**23 项通过、0 失败、3 项未测**（冒烟脚本与结果文件仅在本地保留，不纳入 git）：
  - Paper：21 个可获得构建的正式版全部通过（1.20.1、1.20.2、1.20.4、1.20.5、1.20.6、1.21、1.21.1、1.21.3、1.21.4、1.21.5、1.21.6、1.21.7、1.21.8、1.21.9、1.21.10、1.21.11、26.1.1、26.1.2、26.2、26.3、26.4）。
  - Spigot：1.20.1 与 26.4 通过（均由 Spigot BuildTools 构建对应版本，同一 jar）。
  - 未测：1.20.3、1.21.2、26.1 没有 Paper 构建；Spigot BuildTools 分别把这三个修订映射到 1.20.4、1.21.3、26.1.2，未生成对应准确版本的服务端，因此如实记为“未测”，不拿相邻版本冒充。
- 跨平台限制：真实服务端重启测试在 Windows 上完成；本环境没有可用的 Linux 运行时，因此未做 Linux 原生服务端重启冒烟。Linux 旧版反斜杠路径合并由单元测试和统一的 `File(dataFolder, "recipe.yml")` 路径 API 覆盖。
