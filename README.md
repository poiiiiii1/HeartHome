# 心之家 HeartHome

<p align="center">
  <img src="assets/hearthome-logo.png" alt="HeartHome logo: a heart shaped home with a growing sprout" width="200">
</p>

HeartHome 是 Minecraft Java 版的家庭角色扮演插件。玩家可以在 GUI 中结婚、认亲、收发家书和照料心愿树。所有玩家关系按 UUID 保存；默认使用本地存储，也可切换到 MySQL。ItemsAdder 可美化菜单和自定义物品，PlaceholderAPI 可将信息展示到其他面板。

## 服务端兼容性

HeartHome 1.4.0 使用同一个 JAR，最低要求 Minecraft 1.16.5 和 Java 16，面向采用 Bukkit API 的 Spigot、Paper 及其常规分支。Java 版本也必须满足服务端要求。

| Minecraft 服务端版本 | Java 建议 |
| --- | --- |
| 1.16.5 | Java 16 |
| 1.17.x–1.20.4 | Java 17 |
| 1.20.5–1.21.x | Java 21 |
| 26.1–26.4.1 | Java 25 |

已在 Paper 1.16.5、1.17.1、1.18.2、1.19.4、1.20.4、1.20.6、1.21.1、1.21.11、26.1.2、26.2、26.3 和 26.4.1 上抽测了插件启动、`family status`、菜单物品元数据和生命属性修正。Paper 26.4.1 使用 Alpha 构建；扩展插件和客户端资源包的兼容范围另计。

- 下载：[GitHub Releases](https://github.com/poiiiiii1/HeartHome/releases)。只需要插件时下载 JAR；需要 ItemsAdder 贴图时下载部署 ZIP。
- 基础玩法不依赖 ItemsAdder 或 PlaceholderAPI。安装扩展时，请选择与实际 Minecraft 版本匹配的扩展版本。ItemsAdder 资源包应在目标服务器重新执行 `/iazip` 生成。
- 旧版本会用橡树树叶和树苗替换菜单里的樱花图标。自定义图标可在 `gui.yml` 的对应物品下添加 `fallback-material: PAPER`；没有合适图标时使用纸张。
- 客户端声音包是可选资源，跨 Minecraft 大版本时应按客户端的资源包格式单独适配。
- 不支持 1.16.5 之前的服务端、Folia、Fabric、Forge 或 NeoForge。

## 第一次安装

1. 停服，把 `HeartHome-1.4.0.jar` 放到服务器的 `plugins` 文件夹。需要面板变量时同时安装 PlaceholderAPI。启动服务器。
2. 控制台输入 `family status`。默认应显示 local。首次启动会生成 `plugins/HeartHome/`，改配置时请使用 UTF-8。
3. 玩家输入 `/family` 或 `/hh` 登记角色性别。邀请到来时，`/family` 直接打开待确认页，`/family home` 始终打开主页。
4. 体验完整流程需要三个账号。前两个账号登记不同性别，一方在求婚列表选择另一方并确认，对方打开菜单同意。夫妻一方再邀请第三人，另一方和第三人都同意后才会认亲。子女称谓按第三人的角色性别显示。单个玩家只允许同时参与一份邀请。
5. 进入家庭后，成员点击心愿树浇水，点击信箱给全家寄信。另一名成员下线时也可收信，下次登录会看到信箱数量。

## 从旧版升级

停服并备份插件目录和数据库。移走旧版 HeartHome JAR，只放一份 `HeartHome-1.4.0.jar`。旧版三个配置文件可以保留；新增项在内存中补齐，不会改写磁盘上的自定义配置。若把旧配置迁到 Minecraft 1.19.4 或更早版本，请把心愿树奖励中的 `minecraft:cherry_sapling` 改为 `minecraft:oak_sapling`。从早于 1.3.0 的版本升级且曾自定义 GUI 时，请核对主页第 40 格和手册第 39、41 格有无冲突。

**旧服会保留原有时长。** 旧版默认 30 秒，每秒一次下蹲合计 30 点基础伤害，普通角色只有 20 点生命。想采用新版节奏，请在已有 `config.yml` 的 `intimacy:` 下修改或添加这些子项（不要重复创建同名节点），然后运行 `family reload`。

```yaml
  duration-seconds: 15
  desire-seconds: 10
  semen-regen-percent-per-day: 100
  death-sound: 'hearthome:cry'
```

本地 data.yml 在首次成功写入时升级为 schema 3，上一版留作 data.yml.bak。MySQL 自动补建缺失的表，包括 hh_vitals（前缀可改）。旧的婚姻、家书、统计和历史保留；之前没有记录的死亡计数初始为 0，精液值初始满，女方没有恢复期。回退旧版时请同步还原备份。

## ItemsAdder 内容包

部署包内的 `plugins/ItemsAdder/contents/hearthome` 是可直接复制到 ItemsAdder `contents` 文件夹的完整内容。它包含菜单、家庭、心愿树、避孕药和婴儿物品贴图。停服后复制目录，启动服务器，再运行 `/iazip` 重新生成并分发资源包。未安装或未启用 ItemsAdder 时，插件仍会用原版图标显示菜单。

## 声音包与显示范围

将 `HeartHome-Voices-1.2.0.zip` 保持压缩状态，放进客户端游戏实例的 resourcepacks 文件夹，在“选项 → 资源包”里启用。也可以通过已有的服务器资源包分发流程整合压缩包内的 assets/hearthome 目录。它是独立的客户端资源，不能当作插件放入 plugins。

- 声音包有两个短反应、一组三连元音和一段死亡呼喊，采用合成音色。具体台词以文字显示，不是逐句朗读。默认音效键为 `hearthome:voice`、`hearthome:finish` 和 `hearthome:cry`。未启用声音包时，仍能看到系统台词、听到原版提示音。测试音量时可在有权限的游戏客户端输入 `/playsound hearthome:voice player @s`。请检查“玩家”音量。
- 每位玩家在主页的音符盒中选择“仅双方”或“允许全服”，偏好随档案保存。默认仅双方。两人都选全服时，所有在线玩家都能收到叫声、提示音和带有女方名的台词（含死亡呼喊），不受世界或距离限制。任何一方选择私密，声音和台词就只发给参与者。改选前要先取消当前邀请或互动。两人的确认按钮均会显示本次实际范围。
- 进度条仅两人可见，头顶的爱心对附近玩家可见。可选的配偶通知独立于上述设置，默认为关闭。明细只支持本人在游戏菜单查看，服主可从存档、数据库或备份中读取数据。

## 从邀请到结束

1. 两位成年玩家先登记一男一女两个角色。可单身、已婚或来自两个家庭。双方自行声明成年且自愿参与，插件不自动核验年龄。角色处于子女身份时不能参加。权限为 `hearthome.intimacy`。
2. 输入 `/family guide` 或点击主界面的书。鼠标移到章节图标上可以阅读步骤，点击可以跳转。未登记玩家和子女显示基础章节。有权限的非子女角色可见完整 15 章。
3. 两人站上床面，可以各站同一张床的一半，也可使用距离以内的两张床。不要右键睡觉。若女方面向北，男方应站在她南边。判定以女方的水平视角为准，默认允许正后方左右各 50 度。两人需在同一世界且相距不超过 5 格。
4. 从亲密列表选择在线对象，或输入 `/family intimate 对方名字`。确认关系、伤害和死亡风险、完成后效果、是否通知配偶、台词范围后再发送。另一方输入 `/family` 阅读并同意。若提示站位不符，可在邀请过期前调整后重试。
5. 倒数 3 秒，男方看到“现在下蹲”时按下潜行，再松开。每 20 游戏刻需要一次新的按下，长按或提前连按不能代替下一秒。默认每 6 个有效秒发出一次反应。台词显示为插件前缀、音符、女方名字和文字，不会让玩家账号自动发送聊天。
6. 正式进行时，每次男方重新按下潜行键，女方受到 1 点（半颗心）基础伤害。连按仍然每次造成伤害，进度每秒只加一次。准备和等待选择时不扣血。使用服务器伤害事件，吸收、抗性、无敌或其他插件可能改变实际扣血。中断不返还已受伤害。
7. 新服默认持续 15 秒，性欲值在第 10 秒满。双方各有进度条，女方只显示性欲值和进度。进度 100% 后不用再下蹲，需要保持床面和站位。男方有 20 秒选择结束方式。两项都达到 100% 才能射精，未满时可点灰色按钮刷新，或直接选择不射精。关闭菜单后用 `/family finish` 重开。两种结束方式均有记录，只有射精会清空精液值并播放结束反应。
8. 任一方可输入 `/family stop`。超时、漏按、下线、死亡、离床、方向不符、超出距离、失去权限、默认受到外部伤害时中断。正常完成后个人冷却默认 300 秒，切换对象也生效。中断不算正常完成。

### 恢复、死亡统计与时间

- 男方初始精液值为 100%，不随下蹲或进度增加。射精后变为 0%，随后按游戏时间恢复。速率 100 表示一个游戏日回满，50 表示两天，200 表示半天。配置接受 1–10000 的整数，改动从下次消耗起生效。主菜单点击状态图标可刷新。
- 女方正常完成后，无论男方选择哪种结束方式，最大生命值降低 10%（普通角色从 20 降至 18），并获得缓慢 III，持续一个游戏日。再次完成刷新时限，不叠加扣减。恢复期内重登、重生会同步剩余效果；到期取消本插件的生命修正，不直接补满已损失的血量。
- 一个游戏日为主世界运行 24000 游戏刻，20 TPS 时约 20 分钟。睡觉跳夜、修改昼夜时刻不加速。玩家下线后服务器仍运行则继续计时，停服时暂停。切换或重置主世界时需留意世界累计刻数变化。
- 确认开始后至结束前，女方实际死亡时立即中断。男方收到提示，双方各自累计一次，女方呼喊沿用双方确认的声音范围。外部原因造成的死亡也计入；不死图腾救回不计。不会记录为正常完成或出轨，不会扣除精液值或新增恢复期。原版死亡消息和受伤音效由服务器控制。
- 死亡累计保存在个人档案中，离婚不清零。在主页第 40 格查看；其他面板可用下文的占位符。

### 出轨和记录

按当时的关系记录。双方单身记为双方单身。夫妻之间完成时，夫妻共同次数和各自个人次数增加。与配偶以外的玩家完成时，只有已婚者增加本段婚姻的出轨次数，另一方单身时记为单身参与婚外互动。如果双方有各自的配偶，则各自计一次。不会自动离婚或改变亲子关系。

每人默认保留最近 30 条记录，含对象 UUID、日期时间、关系和结束选择。按当前玩家名显示。离婚会清空本段婚姻的夫妻次数和出轨次数，保留个人记录、累计数、声音偏好和个人冷却。

以下配置位于 config.yml 的 intimacy 节点。

| 键 | 默认值与作用 |
| --- | --- |
| enabled、allow-affairs | 默认均为 true。关闭后者仍允许配偶之间、双方单身之间互动 |
| notify-spouse | false。开启后仅通知在线配偶，不提及第三人的姓名 |
| history-limit | 30。可设 1 至 200，下一次记录时截取最新条目 |
| ready-seconds、choice-seconds | 3、20。准备时间与结束选择时限 |
| duration-seconds、desire-seconds | 15、10。总时长与性欲值蓄满时间，后者不超过总时长 |
| distance、behind-angle | 5.0、50。距离上限与正后方允许偏角 |
| cooldown-seconds、cancel-on-damage | 300、true。个人冷却和外部受伤中断 |
| reaction-seconds | 6。设为 0 关闭中途反应 |
| semen-regen-percent-per-day | 100。每个游戏日自动恢复的百分比 |
| sound、finish-sound、death-sound、chime | 中途、结束、死亡音效；是否附加原版声音 |
| bar-color、bar-style | 进度条颜色和分段样式 |

messages.yml 中的 reactions、release-line、death-line 和 voice-line 可调整台词和显示格式。gui.yml 中的 layout.book、items.help-* 为手册章节。

## 家庭玩法与规则

- 默认仅限异性结婚。将 `rules.opposite-only` 设为 false 可放开性别限制。只有单身玩家能改性别，可通过 `rules.allow-gender-change-when-single` 关闭。默认最多 6 名子女，每次邀请有效 60 秒。
- 子女身份不能结婚或进行亲密互动。子女可主动离家，父母可在名册中选中子女解除认亲。夫妻任何一方都能在二次确认后离婚，所有子女恢复单身，心愿树和本次婚姻的计数清零，个人家书保留。离家不会重置当天的浇水资格。
- 信箱按最新到最旧排列，默认保留每人最近 20 封，每封 80 字，20 秒发送间隔。清空只清自己的信箱。关闭 `mail.enabled` 后仍可阅读和清理已存家书。家书与互动次数会随玩家档案持久保存，管理数据库、备份时请按私密数据处理。
- 邀请、进行中的互动和发送频率限制是内存状态，重启后清除。已完成的关系、纪念日、互动次数和冷却、浇水记录、树与信箱会持久保存。

## 命令与权限

| 命令 | 作用 |
| --- | --- |
| `/family`、`/hh`、`/jiating` | 主界面或待确认邀请 |
| `/family home` | 家庭手册 |
| `/family marry 玩家名` | 查看求婚确认页 |
| `/family adopt 玩家名` | 发起三方认亲确认 |
| `/family guide` | 打开玩法手册 |
| `/family intimate [玩家名]` | 打开对象列表或向指定对象发起确认 |
| `/family sound` | 设置声音和系统台词的范围 |
| `/family history` | 查看个人记录 |
| `/family finish` | 男方在进度完成后重新打开结束选择 |
| `/family accept` | 查看邀请，仍须在 GUI 内点击同意 |
| `/family deny`、`/family stop` | 拒绝、撤回邀请或中断互动 |
| `/family water` | 给全家心愿树浇水 |
| `/family mail`、`/family mail 今天一起去探险吧` | 打开收件箱，或写信给其他家人 |
| `/family status` | 管理员查看存储模式、玩家档案数、修订号 |
| `/family reload` | 没有待处理邀请、互动、保存时重载菜单、消息和规则，存储设置重启生效 |
| `family copy-storage` | 只能在服务器控制台执行，复制到另一种空存储 |

`hearthome.use` 和 `hearthome.intimacy` 默认所有玩家拥有，`hearthome.admin` 默认 OP。若只向指定组开放亲密互动，请在权限插件中对普通组明确设为 false，再对允许的组授予该权限。也可将 `intimacy.enabled` 设为 false 全服关闭。

## 心愿树奖励

每人按 `display.time-zone` 的自然日浇水一次，默认使用 Asia/Shanghai。家庭共享成长值，每次增加 1。四个阶段依次是幼苗、抽枝、花开、结果。下面是 `config.yml` 中整个 tree 节点的替换示例。

```yaml
tree:
  stages: [3, 10, 30]
  rewards:
    daily:
      - 'minecraft:give {player} minecraft:bread 1'
    stage1:
      - 'minecraft:give {player} minecraft:apple 2'
    stage2:
      - 'minecraft:give {player} minecraft:oak_sapling 1'
      - 'minecraft:experience add {player} 50 points'
    stage3:
      - 'minecraft:give {player} minecraft:golden_apple 1'
```

每项可以设置多条控制台命令，关闭某项用 `[]`。命令无需斜杠，可接入已有的经济、点券或礼包插件，例如已安装对应经济命令时可填写 `eco give {player} 100`。这里的变量由本插件替换，`{player}` 为本次触发者，`{uuid}` 为其 UUID，`{growth}` 为更新后成长值，`{stage}` 是 0 至 3 的阶段编号。

每日奖与升级奖可以同时触发，仅发给本次浇水者。达到最终阶段后仍可领每日奖。改变阈值不会补发。默认 daily 为空。系统先保存再执行命令，外部奖励命令失败不会回滚成长或自动重发。在线奖励命令要求玩家执行时仍在服内，名字需为字母、数字、点、下划线或连字符组成的 1 至 32 字符。

## 面板占位符

安装 PlaceholderAPI 后重启即可，无需额外下载扩展。使用 `/papi parse me %hearthome_gender%` 检查注册是否成功。变量名保留下划线，以下例子可用于支持 PlaceholderAPI 的个人面板。

```yaml
- '&d❀ &f%hearthome_gender% &8· &f%hearthome_status%'
- '&d♥ &f%hearthome_spouse% &8· &f相伴 %hearthome_days% 天'
- '&a心愿树 &f%hearthome_tree_stage% &7(%hearthome_tree_growth%)'
- '&6家书 &f%hearthome_mail_count% 封'
```

| 占位符 | 返回值 |
| --- | --- |
| `%hearthome_gender%` | 角色性别 |
| `%hearthome_status%` | 未登记、单身、已婚、儿子、女儿 |
| `%hearthome_married%` | true 或 false |
| `%hearthome_spouse%` | 伴侣名称 |
| `%hearthome_since%` | 结婚日期 |
| `%hearthome_days%` | 已满 24 小时的天数 |
| `%hearthome_parents%` | 双亲名字 |
| `%hearthome_father%`、`%hearthome_mother%` | 父亲、母亲，同性双亲用斜杠分隔 |
| `%hearthome_children%`、`%hearthome_child_count%` | 子女名单及人数 |
| `%hearthome_members%` | 全家名单 |
| `%hearthome_tree_growth%`、`%hearthome_tree_stage%` | 共享成长值与阶段名 |
| `%hearthome_tree_next%` | 升到下一阶段还差多少，满级为 0 |
| `%hearthome_watered%` | 今天是否已浇水，true 或 false |
| `%hearthome_mail_count%` | 已保存的家书总数 |
| `%hearthome_intimacy_count%` | 本段婚姻中的夫妻互动次数 |
| `%hearthome_intimacy_total%` | 本人自 1.1.0 起完成的所有互动次数 |
| `%hearthome_affair_count%` | 本段婚姻内本人的出轨次数 |
| `%hearthome_desire%` | 当前性欲值百分比，未互动时为 0 |
| `%hearthome_semen%` | 男方精液值 0–100，互动外可用；其他角色为 0 |
| `%hearthome_intimacy_kills%` | 作为男方时，女方在互动中死亡的累计次数 |
| `%hearthome_intimacy_deaths%` | 作为女方时，自己在互动中死亡的累计次数 |
| `%hearthome_recovery_seconds%` | 恢复期剩余的游戏秒数，0 表示已恢复 |
| `%hearthome_voice_public%` | 本人是否选择允许全服，实际范围还需看对方的选择 |
| `%hearthome_intimacy_progress%` | 当前进度整数 0–100，未进行时为 0 |
| `%hearthome_intimacy_cooldown%` | 剩余冷却秒数 |

外部面板的刷新频率由面板插件决定。互动数据适合放在本人可见的面板；第三方插件若对其他玩家解析也能拿到对应数值。内置进度条只发给参与的两人。名称取已保存的玩家名，改名后下一次成功保存时更新。

## 本地存储、MySQL 和迁移

`storage: local` 默认使用 `plugins/HeartHome/data.yml`。每次写入在后台进行，先生成临时文件，再原子替换，已有存档时保留上一版 `data.yml.bak`。请在停服后备份。要恢复上一版，先另外留存现有数据文件，再把备份副本命名为 data.yml。若数据损坏或校验失败，插件会报错并停止加载。

MySQL 目标为 MySQL 8 和 InnoDB。先由数据库管理员建立 utf8mb4 数据库，给插件账号分配该库的 CREATE、SELECT、INSERT、UPDATE 权限。插件自动建表，默认是 hh_meta、hh_players、hh_affairs 和 hh_vitals。每组表仅供一个服务器实例写入，不提供跨服实时同步。读写带有版本校验。如果外部修改导致冲突，请先停掉其他写入者、核对数据再重启。存储失败不会自动切换到本地。

```yaml
storage: mysql
mysql:
  host: 127.0.0.1
  port: 3306
  database: minecraft
  user: hearthome
  password: ''
  password-env: HEARTHOME_DB_PASSWORD
  prefix: hh_
  ssl-mode: PREFERRED
  connect-timeout-ms: 5000
  socket-timeout-ms: 8000
```

上例从服务器进程的环境变量 HEARTHOME_DB_PASSWORD 读取密码。若直接填 password，把 password-env 设为空字符串。远程连接可使用 VERIFY_IDENTITY 并配置受信任证书。优先使用服务端提供的 MySQL Connector/J 驱动。如果日志提示未找到驱动，可把官方 MySQL Connector/J 的 JAR 重命名为 `mysql-connector-j.jar` 放入 `plugins/HeartHome/`，随后完整重启。只改连接参数也需要重启。

**已有数据时请先迁移，再切换模式。**

1. 安排维护时间，备份源和目标，确认目标是空库、全新表前缀或未使用过的本地存储。清空在线邀请并等待保存完成。
2. 保持当前 storage 不变，在 config.yml 填好目标信息。控制台运行 `family status` 记录档案数，然后运行 `family copy-storage`。当前为 local 时复制到 mysql，反向同理。
3. 等待控制台显示已核对档案数。迁移使用空目标，不合并、不覆盖已有数据，复制后会读回核对；成功后暂停进一步写入。若失败，检查日志和目标是否已产生记录，保留当前 storage。
4. 成功后立即停服，修改 storage 为目标类型。启动后用 `family status` 核对档案数，检查配偶、子女、心愿树、信箱。源数据保留。若目标已开始写入新数据，切回旧源前先妥善保存新增记录。

## 外观与开发

- `config.yml` 管理存储、邀请、婚姻限制、亲密互动、心愿树、奖励、家书和时区。配置时长的单位为秒，距离为格。
- `messages.yml` 管理消息、身份标签和进度条文字。`gui.yml` 管理页面标题、槽位、物品、名称和说明。使用 & 颜色码。每页固定 54 格，从 0 到 53。确认键名 'yes' 和 'no' 保留引号。列表中间 28 格为自动分页区。
- 在 IDEA 打开 `pom.xml`，选择 JDK 17 或更高版本，加载 Maven 项目，执行 `mvn package`。Windows 也可以在源码根目录运行 `.\build.ps1`，需要 javac、jar、java 和 curl.exe。脚本会下载固定版本编译依赖、核验 SHA-256、执行测试并输出 `target/HeartHome-1.4.0.jar`。
- 以 Spigot API 1.16.5-R0.1 为编译基准，集成 API 为 PlaceholderAPI 2.11.6，测试使用 H2 2.3.232。JAR 内无测试类或外部 API。
- 自动检查覆盖角色、关系、计时、奖励、家书、面板返回值、菜单图标回退、配置、YAML 读回与备份及 H2 MySQL 模式的事务与失败回滚。建议开服前按下表核对。

| 实服操作 | 预期结果 |
| --- | --- |
| 三个玩家按首次安装步骤完成婚姻和认亲 | 双亲和子女各自能看到全家，子女看不到夫妻互动入口 |
| 两人站在床面上按要求同意互动，一人中途走远 | 两人的进度条消失，次数不变，第三人看不到进度条 |
| 夫妻再次同意，男方每秒重新下蹲，100% 时完成选择 | 夫妻次数同步增加，双方进入冷却 |
| 单身与已婚的成年角色互相确认，只有一人允许公开 | 旁观者收不到声音和台词，已婚方记录出轨，单身方记录参与 |
| 两人均允许公开，第三人启用声音包 | 第三人能收到系统台词和音效，看不到双方进度条 |
| 正式开始后，同一秒内松开再按两次，无其他效果 | 女方累计受到 2 点基础伤害，进度只推进一秒 |
| 男方射精后正常完成，双方重新登录 | 精液值从 0% 逐步恢复，女方生命上限为原值的 90% 且缓慢 III，到期解除 |
| 互动中女方死亡 | 双方各增加一次死亡相关统计，叫声按范围播放，无正常完成记录 |
| 三个人各浇一次水，再尝试重复浇水 | 默认成长值到 3，第三人获阶段奖，重复浇水被拒绝 |
| 一人离线时寄信，重启后上线 | 家庭关系、成长值、家书仍在 |
| 在个人面板解析上面的变量 | 看到实际值，未安装 PlaceholderAPI 时仍能使用基础菜单 |
