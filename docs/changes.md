# RainyRecipe 改动清单

基线提交：`4cf081c`。工作分支：`feat/optimization`。

## 第 1 节：P0 数据与解析缺陷

| 任务书条目 | 实际改动 |
|---|---|
| 1 路径写死 | `RecipeConfig` 始终通过 `File(dataFolder, "recipe.yml")` 读写同一个对象。启动时检测旧版带反斜杠文件 `plugins/RainyRecipe\recipe.yml`（Linux 下为文件名的一部分），合并到主文件（主文件优先）、复制备份到 `backups/`，成功后才删除旧文件。 |
| 2 无异常隔离 | `RecipeConfig.readEntries()` 逐条解析，单条坏配置只产生带名称/原因的问题记录并跳过，绝不删除原 YAML；语法坏到整文件无法解析时也保留文件并让插件其余部分继续启用。 |
| 3 名称校验 | 新增 `RecipeKeys`：统一 `lowercase(Locale.ROOT)`，只允许 `[a-z0-9_-]+`。旧配置里的点号嵌套条目会被递归识别并明确提示（YAML 层级问题），不会静默消失。旧的大写名称条目仍可加载并归一化为小写 key，补写/新增时迁移为小写。 |
| 4 结构含空格报参数错误 | 新增 `CommandInputParser`：把子命令后的参数重新拼接，按最外层 `{...}` 截取结构；括号/逗号周围任意空格都相容；支持全角 `，【】｛｝`；末尾可选数量与产物中的空格/数字别名（如 `C418-11`）正确区分。 |
| 5 结构不严格、`!!` | 新增 `RecipeParser.parseShaped`：严格 3 行 × 3 格，错误定位“第 X 行第 Y 格/缺少第 X 行/第 4 行多余/缺少右方括号/右花括号”等；新增严格 `parseShapeless`（1～9 项，空项报序号）。不再使用 `!!`。 |
| 6 空格子与全空 | 有序布局保存完整 3×3 但生成 Bukkit 配方时裁掉外围空行空列，空格用 shape 空格字符表示，从不对空格调用 `setIngredient`；全空结构在解析/添加/加载时拒绝。2×2 裁剪由本地冒烟辅助插件验证可在 2×2 格匹配。 |
| 7 非物品校验 | 删除约 1400 行 `MaterialMap`；新 `MaterialCatalog` 统一只接受 `Material.isItem && Material != AIR`，内置别名目标同样按当前服务端是否是可物品来过滤；中文错误提示明确“不存在或不是可合成物品”。旧表中 129 个非物品名称已审计并移除，见 `docs/alias-audit.md`。 |
| 8 先注册后保存失败不一致 | `RecipeService.add` 检查 `Bukkit.addRecipe` 返回值，注册成功后再调用 `RecipeConfig.setRecipe`；保存失败时 `Bukkit.removeRecipe` 回滚服务端注册并提示。`RecipeService.delete` 同样对移除/保存失败做回滚，重载只移除自己跟踪的 key。 |

## 第 2 节：跨版本兼容（1.20.1+）

1. `compileOnly` 依赖改为 `org.spigotmc:spigot-api:1.20.1-R0.1-SNAPSHOT`；已用 `javap` 确认生成类主版本 61（Java 17）。
2. Kotlin toolchain 改为 17；`plugin.yml` 的 `api-version` 改为带引号的 `'1.20'`。
3. 删除硬编码 `MaterialMap.kt`。中文物品名改为读取**内置的全版本离线语言包**，不再联网下载：
   - `tools/build_bundled_lang.py` 从 Mojang 获取 1.20.1 及以上全部正式版的官方 `zh_cn.json`（SHA-1/大小校验），只保留 `item.minecraft.*` / `block.minecraft.*`，按语义版本排序；
   - 合并格式 `lang/zh_cn_versions.json.gz`：`baseVersion` + `versions`（24 个版本标记）+ `base`（公共译名只存一份）+ `overrides`（仅保存相对上一版本新增/修改/删除的键，`null` 表示删除）；当前获取的 24 个版本官方文件一致，完整包仅约 26 KB；
   - `BundledLanguagePack` 在运行时提取 `Bukkit.getBukkitVersion()` 中的 Minecraft 版本（兼容 Paper 26.x 的 `26.1.1.build.29-R0.1-SNAPSHOT`），选择不高于服务端的最高版本标记并应用增量；
   - `LanguageService` 只读内置 gzip 资源与可选的手动 `plugins/RainyRecipe/zh_cn.json` 覆盖文件，**启动与 `/rainyrecipe reload` 均不发起任何网络请求**；手动文件损坏时记录警告并继续使用内置包；
   - `MaterialCatalog.applyLanguage` 使用 `Material.matchMaterial` 对应译名并只保留当前服务端 `isItem && 非 AIR` 物品；
   - 原联网客户端、异步下载、版本磁盘缓存及“等待语言数据”的 `pending` 状态已全部删除；内置包没有语言缺失窗口，解析不到的名称按真实坏配置处理。
4. 保留旧中文名：
   - `tools/generate_aliases.py` 解析旧映射（取旧 `HashBiMap` 最后一次赋值），与官方 `zh_cn.json` 和 Spigot 1.20.4 有效物品表比对；
   - 结果为 1382 个旧名称中 1253 个指向有效物品：1195 个由官方译名直接覆盖，58 个写入 `aliases_zh.yml`，129 个旧非物品按 P0 移除；
   - `SCUTE → TURTLE_SCUTE`、`CHAIN → IRON_CHAIN` 用候选列表 `[新 ID, 旧 ID]` 按运行服务端可用性选择；
   - 锻造模板、音乐唱片、旗帜图案等官方同名的旧具体名称全部保留在 58 条别名里，无法自动区分的官方重名返回候选项列表而不是随便选一个；
   - 每个内置别名都在单元测试中验证在 1.20.1 API 上可解析为有效物品。
5. 查找顺序：用户 `aliases.yml` → 内置 `aliases_zh.yml` → 官方译名 → 英文 ID（含 `minecraft:` 前缀、大小写不敏感），由 `NameResolver` 实现并有单元测试。
6. 持久化：新存/补写均保留 `recipe`、`item` 中文字段，同时保存 `type`、`ingredients-id`、`item-id`、`amount`；加载优先使用 ID。旧配置成功加载后批量补写 ID（一次保存，失败整体回滚内存）。
7. 新增 `aliases.yml` 默认资源并在数据目录生成；`reload` 同时重读语言与用户别名。

## 第 3 节：工程与代码质量

- 去掉 shadowJar 的 `D:\java\server\plugins` 写死目录，输出改回 `build/libs`；新增可选 `deployJar` 任务，通过 `-PdeployDir=...` 部署。
- 删除 `guava`、`fastjson2` 依赖；JSON 使用服务端自带 Gson API，别名/配置用 Bukkit `YamlConfiguration`；不再使用 `BiMap`。
- Shadow 插件升级到 `com.gradleup.shadow:9.6.1`，Kotlin 标准库 relocate 到 `top.rainydrm.libs.kotlin`，正式 jar 约 1.9 MB 且不再带 `kotlin/` 原始包。
- 清理子模块重复仓库、`mavenLocal()`；根构建脚本不再应用无用的 Kotlin 插件/Java 11 toolchain；构建统一使用 Gradle 9.6.1。
- 删除 `Ce.kt` 与旧 `RecipeUtil.kt`，新增解析器、名称校验、名称解析、别名资源、内置语言包版本标记/增量/手动覆盖、配置持久化/回滚/迁移单元测试。
- `RecipeUtil` 旧结构由 `RecipeParser`/`RecipeLayout`（单个 3×3 模型）取代；`BukkitRainyRecipe.getInstance()` 与 `ConfigUtil`/`RecipeConfig` 的全局 object 单例全部移除，依赖通过构造参数注入。
- 删除 Tab 补全中的 `info` 日志；所有日志使用插件 `logger`；`Bukkit.getLogger()` 不再使用。
- 命令消息统一前缀 `[RainyRecipe]`、中文说明和带示例的用法；未知子命令显示帮助；错误输入不会打堆栈。
- `plugin.yml` 补全 `usage`、别名 `rr`、`addshapeless`/`info` 权限，`delete`/`list`/`reload` 默认 OP 并全部挂到 `RainyRecipe.*` 下。
- 修复含中文的 Windows 项目路径下测试 worker 的 `@argfile` 编码问题：根因是守护进程被强制 `-Dfile.encoding=UTF-8`，而 Windows Java launcher 按本地代码页读取 `@argfile`；现 `gradle.properties` 只保留 `-Xmx2g`，资源过滤显式设置 `filteringCharset = "UTF-8"`，Java 编译显式 UTF-8。

## 第 4 节：功能补全

- `add` 增加末尾可选 `[数量]`，默认 1，校验 `1..ItemStack.maxStackSize`；结果 `ItemStack` 带数量；写入 `amount`。
- `addshapeless` 支持 1～9 个原料（`{a,b,c}`），生成 `ShapelessRecipe`，配置 `type: shapeless`。
- `delete` 同时移出服务端配方、玩家配方书与配置，只能删除本插件已保存/已注册配方。
- `list [页码]` 每页 8 条，显示序号、名称、产物中文名、数量、英文 ID 和类型。
- `info` 显示 3×3 网格或无序原料列表、产物中文名与数量、类型；旧中文别名在解析一致时优先展示原中文名。
- `reload` 重读别名/本地语言，先移除本插件已注册配方再加载配置，输出成功/失败/等待数量和失败详情。
- `help` 列出全部用法与示例；未知子命令显示帮助。
- 控制台可执行全部命令（本地冒烟测试全部通过控制台驱动）；Tab 完成子命令权限过滤、`delete`/`info` 的已有配方名、`list` 页码、产物名，以及 `{...}` 结构内正在输入的原料名（结构被空格拆成多个参数也能识别当前格）。
- 添加/删除后遍历在线玩家调用 `discoverRecipe`/`undiscoverRecipe`，配合服务端全局配方表使在线玩家无需重进即可合成/看不到已删配方；本地冒烟辅助插件用 `Bukkit.getCraftingRecipe` 实测工作台矩阵匹配。

## 测试与辅助设施

- 仓库内只提交单元测试（`Bukkit-RainyRecipe/src/test`）以及 `tools/fetch_mojang_lang.py`、`tools/build_bundled_lang.py`、`tools/generate_aliases.py`、`tools/analyze_old_map.py` 这几个语言包/别名构建与审计工具。
- 冒烟测试相关的辅助校验插件、驱动脚本、语言模拟脚本、服务端缓存和结果文件全部仅保存在本地，已加入 `.gitignore`，不提交到 git，也不打进正式 jar。单元测试与冒烟测试的结果如下所示。

## 自主改动（第 7 节）

1. **原子保存与内存回滚**：任务书只要求 add 保存失败回滚服务端注册；实现同时让 `RecipeConfig.setRecipe`/`removeRecipe` 保存失败时回滚内存 YAML，并用同目录临时文件原子替换，降低 Windows/Linux 断电写坏配置的概率。
2. **旧配置自动补写 ID**：任务书要求“保存时保留中文字段并另存 ID”；实现会在旧配置成功加载后主动补写，使下一次启动不依赖中文名解析，直接用保存的英文 ID 加载。失败只记警告，不删除原配置。
3. **别名目标支持候选列表**：为兼容 1.20.5/1.21.9 的常量改名，`aliases.yml` 与内置别名值允许 ID 列表，按运行服务端有效物品选择；不依赖服务端兼容改写。
4. **命令即时同步配方书**：调用 `discoverRecipe`/`undiscoverRecipe`，让在线玩家在 add/delete 后立即在工作台配方书看到/看不到变化，无需等待重进（服务端全局匹配本来即生效）。
5. **Tab 补全更贴近输入**：结构内补全保留当前参数中结构前缀（例如把 `{[皮革,下` 补成 `{[皮革,下界合金锭`），且在含空格的结构里定位到正在输入的那一格；产物补全优先中文名。
6. **内置全版本压缩语言包（替代联网下载）**：不仅打包当前版本语言文件，而是按“公共 base + 版本标记列表 + 版本增量 overrides + gzip”合并全部 1.20.1+ 正式版官方译名；公共译名只存一份，当前包约 26 KB，启动零网络请求，同时保留管理员手动 `zh_cn.json` 覆盖能力。
7. **`info`/`list` 同时显示英文 ID**：中文名后附英文 ID，便于重名/旧别名排查和跨语言管理员核对。
8. **非物品旧名称审计产物**：把被移除的 129 个旧常量名称单列在 `docs/alias-audit.md`，而不是直接丢掉；便于需要确认旧名称去向的人核对。

## 实际测试结果

- 单元测试：`./gradlew test`，36 个测试全部通过（Gradle 9.6.1、JDK 17、Windows）。覆盖解析器、名称校验、名称查找优先级/歧义、别名资源、内置语言包版本标记/增量选择、实际资源离线解析常用名称、手动 `zh_cn.json` 覆盖、Paper 26.x 版本提取、配置读写/回滚/迁移/补写 ID。
- 内置语言包：24 个正式版标记（1.20.1～26.4）、2807 条基础译名、25,622 字节 gzip 资源已打进正式 jar；Paper 1.20.1 与 26.4 启动日志确认使用“内置合并语言包”，日志中无任何插件联网下载/缓存读取行为，中文配方与辅助插件断言全部通过。
- 服务端冒烟：使用内置语言包的新 jar 全量重跑，23 项通过、0 失败、3 项未测；同一正式 jar 与独立辅助校验插件真实启动无头服务端，执行添加/空格结构/数量/无序/2×2 裁剪/错误输入/list/info/delete/reload/重启/配方形状与原料/产物数量与 `Bukkit.getCraftingRecipe` 匹配断言，并扫描插件异常。
  - Paper 通过：1.20.1、1.20.2、1.20.4、1.20.5、1.20.6、1.21、1.21.1、1.21.3、1.21.4、1.21.5、1.21.6、1.21.7、1.21.8、1.21.9、1.21.10、1.21.11、26.1.1、26.1.2、26.2、26.3、26.4。
  - Spigot 通过：1.20.1、26.4（Spigot BuildTools 分别构建，Java 17 / Java 25）。
  - 未测：1.20.3、1.21.2、26.1。原因：没有对应 Paper 构建；用 BuildTools 回退时分别被映射到 1.20.4、1.21.3、26.1.2（已核对 `BuildData/info.json` 与产物），无法得到准确目标版本的服务端，故不冒充通过。
- 说明：完整构建编号、通道、耗时表仅保存在本地，不随仓库提交；部分版本 Paper 最新可用构建为 ALPHA 通道，记录时如实标注。
- 冒烟测试代码、辅助插件与服务器缓存均在 `.gitignore` 忽略的本地目录/文件中；未把测试用辅助插件或服务器 jar 打进正式 jar。
- 未做/未测：Linux 原生服务端重启（本环境无可运行 Linux/WSL 发行版或 Docker 守护进程），因此只完成 Windows 实际重启与跨平台路径的单元测试/代码审查；未在带真人客户端的服务端上点开配方书截图验证（服务端配方匹配与 `discoverRecipe`/`undiscoverRecipe` API 已由辅助插件/代码路径验证）。
