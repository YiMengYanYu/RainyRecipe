# 旧中文名兼容审计

本报告由 `tools/generate_aliases.py` 生成。

- 旧 `MaterialMap` 最终生效的名称数：1382
- 其中指向有效物品（Spigot API 1.20.4 `Material.isItem`）的名称数：1253
- 已由官方译名直接覆盖、无需写入别名的名称数：1195
- 写入 `aliases_zh.yml` 的兼容别名数：58
- 旧表中指向非物品、按 P0 要求移除的名称数：129

## 兼容别名

| 旧中文名 | 英文 ID（按优先级） |
|---|---|
| 黏土块 | clay |
| 海岸盔甲纹饰 | coast_armor_trim_smithing_template |
| 苦力怕盾徽 | creeper_banner_pattern |
| 沙丘盔甲纹饰 | dune_armor_trim_smithing_template |
| 眼眸盔甲纹饰 | eye_armor_trim_smithing_template |
| 花朵盾徽 | flower_banner_pattern |
| 地球 | globe_banner_pattern |
| 雇主盔甲纹饰 | host_armor_trim_smithing_template |
| 锁链 | iron_chain, chain |
| Mojang盾徽 | mojang_banner_pattern |
| C418-11 | music_disc_11 |
| C418-13 | music_disc_13 |
| SamuelÅberg-5 | music_disc_5 |
| C418-blocks | music_disc_blocks |
| C418-cat | music_disc_cat |
| C418-chirp | music_disc_chirp |
| C418-far | music_disc_far |
| C418-mal | music_disc_mall |
| C418-mellohi | music_disc_mellohi |
| LenaRaine-otherside | music_disc_otherside |
| LenaRaine-Pigstep | music_disc_pigstep |
| LenaRaine-Relic | music_disc_relic |
| C418-stal | music_disc_stal |
| C418-strad | music_disc_strad |
| C418-wait | music_disc_wait |
| C418-ward | music_disc_ward |
| 下界合金升级 | netherite_upgrade_smithing_template |
| 猪鼻 | piglin_banner_pattern |
| 牧民盔甲纹饰 | raiser_armor_trim_smithing_template |
| 肋骨盔甲纹饰 | rib_armor_trim_smithing_template |
| 哨兵盔甲纹饰 | sentry_armor_trim_smithing_template |
| 塑造盔甲纹饰 | shaper_armor_trim_smithing_template |
| 幽静盔甲纹饰 | silence_armor_trim_smithing_template |
| 头颅盾徽 | skull_banner_pattern |
| 猪鼻盔甲纹饰 | snout_armor_trim_smithing_template |
| 尖塔盔甲纹饰 | spire_armor_trim_smithing_template |
| 潮汐盔甲纹饰 | tide_armor_trim_smithing_template |
| 鳞甲 | turtle_scute, scute |
| 恼鬼盔甲纹饰 | vex_armor_trim_smithing_template |
| 监守盔甲纹饰 | ward_armor_trim_smithing_template |
| 涂蜡铜块 | waxed_copper_block |
| 涂蜡切制铜块 | waxed_cut_copper |
| 涂蜡切制铜台阶 | waxed_cut_copper_slab |
| 涂蜡切制铜楼梯 | waxed_cut_copper_stairs |
| 斑驳的涂蜡铜块 | waxed_exposed_copper |
| 斑驳的涂蜡切制铜块 | waxed_exposed_cut_copper |
| 斑驳的涂蜡切制铜台阶 | waxed_exposed_cut_copper_slab |
| 斑驳的涂蜡切制铜楼梯 | waxed_exposed_cut_copper_stairs |
| 氧化的涂蜡铜块 | waxed_oxidized_copper |
| 氧化的涂蜡切制铜块 | waxed_oxidized_cut_copper |
| 氧化的涂蜡切制铜台阶 | waxed_oxidized_cut_copper_slab |
| 氧化的涂蜡切制铜楼梯 | waxed_oxidized_cut_copper_stairs |
| 锈蚀的涂蜡铜块 | waxed_weathered_copper |
| 锈蚀的涂蜡切制铜块 | waxed_weathered_cut_copper |
| 锈蚀的涂蜡切制铜台阶 | waxed_weathered_cut_copper_slab |
| 锈蚀的涂蜡切制铜楼梯 | waxed_weathered_cut_copper_stairs |
| 向导盔甲纹饰 | wayfinder_armor_trim_smithing_template |
| 荒野盔甲纹饰 | wild_armor_trim_smithing_template |

## 旧表中被移除的非物品名称

这些条目在旧表中映射到 `AIR`、墙上告示牌、作物茎、盆栽、传送门等非物品常量，
原本就无法作为合成原料或产物；按任务书 P0 第 7 条不再保留为物品名称。

| 旧中文名 | 旧 Material 常量 |
|---|---|
| 墙上的悬挂式金合欢木告示牌 | ACACIA_WALL_HANGING_SIGN |
| 墙上的金合欢木告示牌 | ACACIA_WALL_SIGN |
| 空气 | AIR |
| 结果的西瓜茎 | ATTACHED_MELON_STEM |
| 结果的南瓜茎 | ATTACHED_PUMPKIN_STEM |
| 竹笋 | BAMBOO_SAPLING |
| 墙上的悬挂式竹告示牌 | BAMBOO_WALL_HANGING_SIGN |
| 墙上的竹告示牌 | BAMBOO_WALL_SIGN |
| 大型垂滴叶茎 | BIG_DRIPLEAF_STEM |
| 墙上的悬挂式白桦木告示牌 | BIRCH_WALL_HANGING_SIGN |
| 墙上的白桦木告示牌 | BIRCH_WALL_SIGN |
| 插上黑色蜡烛的蛋糕 | BLACK_CANDLE_CAKE |
| 插上蓝色蜡烛的蛋糕 | BLUE_CANDLE_CAKE |
| 墙上的脑纹珊瑚扇 | BRAIN_CORAL_WALL_FAN |
| 插上棕色蜡烛的蛋糕 | BROWN_CANDLE_CAKE |
| 气泡柱 | BUBBLE_COLUMN |
| 墙上的气泡珊瑚扇 | BUBBLE_CORAL_WALL_FAN |
| 插上蜡烛的蛋糕 | CANDLE_CAKE |
| 洞穴空气 | CAVE_AIR |
| 洞穴藤蔓 | CAVE_VINES |
| 洞穴藤蔓植株 | CAVE_VINES_PLANT |
| 墙上的悬挂式樱花木告示牌 | CHERRY_WALL_HANGING_SIGN |
| 墙上的樱花木告示牌 | CHERRY_WALL_SIGN |
| 可可果 | COCOA |
| 墙上的苦力怕的头 | CREEPER_WALL_HEAD |
| 墙上的悬挂式绯红木告示牌 | CRIMSON_WALL_HANGING_SIGN |
| 墙上的绯红木告示牌 | CRIMSON_WALL_SIGN |
| 插上青色蜡烛的蛋糕 | CYAN_CANDLE_CAKE |
| 墙上的悬挂式深色橡木告示牌 | DARK_OAK_WALL_HANGING_SIGN |
| 墙上的深色橡木告示牌 | DARK_OAK_WALL_SIGN |
| 墙上的失活脑纹珊瑚扇 | DEAD_BRAIN_CORAL_WALL_FAN |
| 墙上的失活气泡珊瑚扇 | DEAD_BUBBLE_CORAL_WALL_FAN |
| 墙上的失活火珊瑚扇 | DEAD_FIRE_CORAL_WALL_FAN |
| 墙上的失活鹿角珊瑚扇 | DEAD_HORN_CORAL_WALL_FAN |
| 墙上的失活管珊瑚扇 | DEAD_TUBE_CORAL_WALL_FAN |
| 墙上的龙首 | DRAGON_WALL_HEAD |
| 末地折跃门 | END_GATEWAY |
| 末地传送门 | END_PORTAL |
| 火 | FIRE |
| 墙上的火珊瑚扇 | FIRE_CORAL_WALL_FAN |
| 霜冰 | FROSTED_ICE |
| 插上灰色蜡烛的蛋糕 | GRAY_CANDLE_CAKE |
| 插上绿色蜡烛的蛋糕 | GREEN_CANDLE_CAKE |
| 墙上的鹿角珊瑚扇 | HORN_CORAL_WALL_FAN |
| 墙上的悬挂式丛林木告示牌 | JUNGLE_WALL_HANGING_SIGN |
| 墙上的丛林木告示牌 | JUNGLE_WALL_SIGN |
| 海带植株 | KELP_PLANT |
| 熔岩 | LAVA |
| 装有熔岩的炼药锅 | LAVA_CAULDRON |
| 插上淡蓝色蜡烛的蛋糕 | LIGHT_BLUE_CANDLE_CAKE |
| 插上淡灰色蜡烛的蛋糕 | LIGHT_GRAY_CANDLE_CAKE |
| 插上黄绿色蜡烛的蛋糕 | LIME_CANDLE_CAKE |
| 插上品红色蜡烛的蛋糕 | MAGENTA_CANDLE_CAKE |
| 墙上的悬挂式红树木告示牌 | MANGROVE_WALL_HANGING_SIGN |
| 墙上的红树木告示牌 | MANGROVE_WALL_SIGN |
| 西瓜茎 | MELON_STEM |
| 移动的活塞 | MOVING_PISTON |
| 下界传送门 | NETHER_PORTAL |
| 墙上的悬挂式橡木告示牌 | OAK_WALL_HANGING_SIGN |
| 墙上的橡木告示牌 | OAK_WALL_SIGN |
| 插上橙色蜡烛的蛋糕 | ORANGE_CANDLE_CAKE |
| 墙上的猪灵的头 | PIGLIN_WALL_HEAD |
| 插上粉红色蜡烛的蛋糕 | PINK_CANDLE_CAKE |
| 活塞头 | PISTON_HEAD |
| 瓶子草植株 | PITCHER_CROP |
| 墙上的玩家的头 | PLAYER_WALL_HEAD |
| 金合欢树苗盆栽 | POTTED_ACACIA_SAPLING |
| 绒球葱盆栽 | POTTED_ALLIUM |
| 杜鹃花丛盆栽 | POTTED_AZALEA_BUSH |
| 蓝花美耳草盆栽 | POTTED_AZURE_BLUET |
| 竹子盆栽 | POTTED_BAMBOO |
| 白桦树苗盆栽 | POTTED_BIRCH_SAPLING |
| 兰花盆栽 | POTTED_BLUE_ORCHID |
| 棕色蘑菇盆栽 | POTTED_BROWN_MUSHROOM |
| 仙人掌盆栽 | POTTED_CACTUS |
| 樱花树苗盆栽 | POTTED_CHERRY_SAPLING |
| 矢车菊盆栽 | POTTED_CORNFLOWER |
| 绯红菌盆栽 | POTTED_CRIMSON_FUNGUS |
| 绯红菌索盆栽 | POTTED_CRIMSON_ROOTS |
| 蒲公英盆栽 | POTTED_DANDELION |
| 深色橡树树苗盆栽 | POTTED_DARK_OAK_SAPLING |
| 枯萎的灌木盆栽 | POTTED_DEAD_BUSH |
| 蕨盆栽 | POTTED_FERN |
| 盛开的杜鹃花丛盆栽 | POTTED_FLOWERING_AZALEA_BUSH |
| 丛林树苗盆栽 | POTTED_JUNGLE_SAPLING |
| 铃兰盆栽 | POTTED_LILY_OF_THE_VALLEY |
| 红树胎生苗盆栽 | POTTED_MANGROVE_PROPAGULE |
| 橡树树苗盆栽 | POTTED_OAK_SAPLING |
| 橙色郁金香盆栽 | POTTED_ORANGE_TULIP |
| 滨菊盆栽 | POTTED_OXEYE_DAISY |
| 粉红色郁金香盆栽 | POTTED_PINK_TULIP |
| 虞美人盆栽 | POTTED_POPPY |
| 红色蘑菇盆栽 | POTTED_RED_MUSHROOM |
| 红色郁金香盆栽 | POTTED_RED_TULIP |
| 云杉树苗盆栽 | POTTED_SPRUCE_SAPLING |
| 火把花盆栽 | POTTED_TORCHFLOWER |
| 诡异菌盆栽 | POTTED_WARPED_FUNGUS |
| 诡异菌索盆栽 | POTTED_WARPED_ROOTS |
| 白色郁金香盆栽 | POTTED_WHITE_TULIP |
| 凋灵玫瑰盆栽 | POTTED_WITHER_ROSE |
| 细雪 | POWDER_SNOW |
| 装有细雪的炼药锅 | POWDER_SNOW_CAULDRON |
| 南瓜茎 | PUMPKIN_STEM |
| 插上紫色蜡烛的蛋糕 | PURPLE_CANDLE_CAKE |
| 墙上的红石火把 | REDSTONE_WALL_TORCH |
| 红石线 | REDSTONE_WIRE |
| 插上红色蜡烛的蛋糕 | RED_CANDLE_CAKE |
| 墙上的骷髅头颅 | SKELETON_WALL_SKULL |
| 灵魂火 | SOUL_FIRE |
| 墙上的灵魂火把 | SOUL_WALL_TORCH |
| 墙上的悬挂式云杉木告示牌 | SPRUCE_WALL_HANGING_SIGN |
| 墙上的云杉木告示牌 | SPRUCE_WALL_SIGN |
| 甜浆果丛 | SWEET_BERRY_BUSH |
| 高海草 | TALL_SEAGRASS |
| 火把花植株 | TORCHFLOWER_CROP |
| 绊线 | TRIPWIRE |
| 墙上的管珊瑚扇 | TUBE_CORAL_WALL_FAN |
| 缠怨藤植株 | TWISTING_VINES_PLANT |
| 虚空空气 | VOID_AIR |
| 墙上的火把 | WALL_TORCH |
| 墙上的悬挂式诡异木告示牌 | WARPED_WALL_HANGING_SIGN |
| 墙上的诡异木告示牌 | WARPED_WALL_SIGN |
| 喷溅之箭 | WATER |
| 装有水的炼药锅 | WATER_CAULDRON |
| 垂泪藤植株 | WEEPING_VINES_PLANT |
| 插上白色蜡烛的蛋糕 | WHITE_CANDLE_CAKE |
| 墙上的凋灵骷髅头颅 | WITHER_SKELETON_WALL_SKULL |
| 插上黄色蜡烛的蛋糕 | YELLOW_CANDLE_CAKE |
| 墙上的僵尸的头 | ZOMBIE_WALL_HEAD |
