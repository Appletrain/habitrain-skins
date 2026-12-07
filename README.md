# 哈比列车皮肤包（habitrain_skins）

皮肤和动作开发：运行 `./gradlew -I tools/workbench.gradle runClient --no-daemon --offline`，启动一次后热重载模型、贴图和资源动作，支持人物、双视角、左右手、时间轴及截图序列导出。详见 [开发工作台使用说明](docs/skin-workbench.md)。

`1.0.64` 修复 **翠影爪刃** 尾环表面的斑点与闪烁：固定颜色 UV 从深绿/浅绿的贴图边界移到像素色块中心。
生成器同步修正手持网格和静态模型，并在构建时检查固定 UV 附近的采样颜色是否一致。

`1.0.61` 新增红色品质枪皮 **沙漠之鹰**（`revolver/deagle`），沿用 USP-S 的 MCS2 原始骨骼移植流程；移除打印流枪皮。
CT/T 匕首、USP-S、沙漠之鹰和三种背挂 AWP 均为红色品质。
通过抽奖补齐的 `SkinCardText` API，在这七款皮肤的衣柜卡片右下角标注 **作者：放弃思考の乔孙**。
依赖抽奖补齐 **1.1.52 或更新版本**。

包含三种红色品质背部皮肤：**背挂 AWP**（`back/awp`）、
**背挂 AWP · 巨龙传说**（`back/awp_dragon_lore`）、**背挂 AWP · 渐变之色**（`back/awp_fade`）。
使用 Mike 提供的 MCS2 AWP 资源包原始枪身模型、贴图与各自对应的瞄准镜，斜挂在背部，
跟随玩家躯干姿态；仅移植静态外观，无射击、换弹、枪声或武器功能，也无需安装 TACZ/MCS2。
三种外观的背挂位置统一上移 7 个模型像素，枪托贴近腰部，枪管从肩部向上伸出。
管理员执行以下指令解锁后，在 `/hlt skins` 的“背部”分类装备：

```mcfunction
/hlt skins unlock @s back awp
/hlt skins unlock @s back awp_dragon_lore
/hlt skins unlock @s back awp_fade
```

资源再生成：`python tools/import_awp_back.py`。构建：`./gradlew build --no-daemon`。
实际客户端验证：`./gradlew -I tools/awp-smoke.gradle runClient --no-daemon --offline`；
截图和检查结果输出到 `build/awp-client-run/`，测试代码不进入发布 JAR。

`1.0.54` 新增白色品质背部皮肤 **原版鞘翅**（`back/elytra`），依赖抽奖补齐 **1.1.51 或更新版本**。
解锁：`/hlt skins unlock @s back elytra`，随后在 `/hlt skins` 的“背部”分类装备。
装备、存档、本人和其他玩家的同步及衣柜预览使用抽奖补齐背部 API。
外观直接使用 MC 1.21.1 的鞘翅模型和默认灰色贴图，保留原版蹲下/滑翔姿态；不占胸甲槽，不提供飞行能力。
佩戴时隐藏披风，实际穿戴鞘翅时使用原版装备渲染，避免重叠；衣柜恢复默认会移除背饰。
客户端验证：`./gradlew -I tools/elytra-smoke.gradle runClient --no-daemon`，创建一次性平坦世界，检查实际模型绘制、
蹲下/滑翔姿态、隐身、披风遮挡、真实鞘翅去重、背部 API 装备与撤销、衣柜恢复默认及观察者追踪同步。
截图和验证结果输出到 `build/elytra-client-run/`，测试代码不进入发布 jar。

`1.0.53` 修复未实际持有 USP-S 时衣柜预览反复重播拔枪第一帧。
依赖抽奖补齐 **1.1.49 或更新版本**，接入其公开枪声 API 与独立预览上下文。
USP-S、沙鹰的预览管理面板均有“枪声：开/关”；默认开启，按射手和皮肤保存。
关闭后所有人听这位玩家使用该皮肤开枪都会使用原版声音，持枪及射击动画正常播放。
接口说明见抽奖补齐的 `docs/skin-sounds-api.md`。

`1.0.52` 的 **USP-S** 手枪皮肤（`revolver/usp_s`）：来自 Mike 提供的
`MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip`，使用默认黑色 USP 和固定消音器。
原枪身/消音器贴图、任意角度模型、发光准星及原骨骼关键帧均保留；第一人称使用玩家自己的双手皮肤，
支持左右主手、拔枪、射击后坐、视觉换弹、检视以及走路/跑步动作。背包、衣柜与掉落物也使用完整三维模型。
枪声使用枪包原有的消音射击音效：自己开枪为 `usp_01`，旁人开枪为 `usp_3p`；替换原枪声，避免叠加。
保留原枪声的位置、音量、音高和距离衰减，其他手枪皮肤照常播放原有枪声。
射击命中、伤害、射程、弹量、弹匣、冷却与角色规则全部由现有哈比列车手枪决定，未注册新武器，也不需要 TACZ。

管理员解锁：`/hlt skins unlock @s revolver usp_s`，然后在 `/hlt skins` 的手枪分区装备。
默认 **I** 检视、**R** 展示换弹，可在按键设置中修改；展示换弹不补充弹药。原版确认开枪后播放后坐和换弹展示，
再次开枪立即打断展示。第三人称观察到的射击由原版射手通知触发；按键检视与手动换弹展示仅在本地播放。
移植视觉资源和消音枪声，不引入枪包的弹药数据、配件功能、配方或脚本。

资源再生成：`python tools/import_usp_s.py`。构建：`./gradlew build --no-daemon`。
实际客户端验证：`./gradlew -I tools/client-smoke.gradle -PuspSmoke runClient --no-daemon`，
在一次性平坦世界中检查完整网格和两张图集贴图、真实双手渲染、左右手与副手占用、双视角以及物品耐久不变，
截图输出到 `build/client-smoke-run/screenshots/usp-*.png`，完成标记为 `USP_WORLD_OK`。
可追加 `-PwithFirstPerson` 和 `-PfirstPersonJar=<测试 jar 路径>` 复查 FirstPerson Model 兼容；测试代码与依赖不进入发布 jar。

`1.0.50` 强化 **翠影爪刃** 的打击感（靠节奏对比而非整体加速），第一/第三人称共用同一时间轴：
起手下压更深、手腕反扣、短暂绷住；出刀先慢后快，前臂领先、手腕滞后再甩出，冲过高点后急停、小幅回弹再定住；
高位悬停后刀的重量带着手臂加速落下，回到护势时略沉再弹回。蓄力把护势拉进同一蓄势姿态，满蓄片刻后手臂轻颤；
松手直接从出刀段开始，不再重复下压（普通挥手仍保留完整起手）。第一人称镜头随蓄势微沉、在急停点上挑到峰值，再反向回摆一次归位。
第三人称新增躯干扭转与前倾/后仰（头部反向抵消，视线不变），空手随出刀反向甩臂配重，走路摆动保持原样。
慢动作复查：`./gradlew -I tools/client-smoke.gradle -PclawSmoke -PclawReview runClient --no-daemon`（先 `./gradlew build --no-daemon`），
再运行 `python tools/preview_claw_review.py` 输出分段帧表与实速/四倍慢速视频到 `build/claw-review/`。

`1.0.49` 重做 **苍星织梦** 全部动作，改为关键帧时间轴（单调三次插值，第一/第三人称双轨、同一时间），任何打断都从画面上的当前姿态平滑过渡：
拔杖时后撤蓄势、上甩并在掌中翻转一圈，冲过头后回稳；蓄力先下沉聚气，再把法杖高举压到脑后，空手前伸瞄准、肩背后拧，持续蓄力时手臂有轻微颤动；
松手约 0.1 秒加速砸下，法杖带鞭打滞后，在命中点急停并小幅回弹，身体前倾回拧、空手后摆配重，爆晶与冲击帧对齐，第一人称镜头下震；
普通挥手改为独立的横扫；确认击杀在重击收势后接一次转杖高举；短按只下沉并带小火花。第一人称的转杖在画面平面内进行，不会扫进镜头。
慢动作复查：`./gradlew -I tools/client-smoke.gradle -PwandSmoke -PwandReview runClient --no-daemon`（服务端 2 tick/s，每 100 ms 截一帧，第一人称与侧面/正面两个假人同屏同步），
再运行 `python tools/preview_wand_review.py` 输出分段帧表与实速/四倍慢速视频到 `build/wand-review/`。

`1.0.48` 暗影长矛迁移为枪皮肤（`revolver/dark_spear`），模型、贴图与语言键同步迁移，左右手持握改用枪类姿态。解锁命令：`/hlt skins unlock @s revolver dark_spear`。

`1.0.47` 七款新增皮肤改为蓝色品质，目录主题色同步采用蓝色品质色。

`1.0.46` 七款新增皮肤按翠影爪刃的实际几何长度统一缩放；第一/第三人称左右手、衣柜预览、掉落与展示框使用各自对应的爪刀尺寸。缩放时重新计算握点位置，保持手掌锚点稳定；导入器直接读取爪刀资源作为尺寸基准。

`1.0.45` 导入七个 Blockbench 模型及其原始内嵌贴图，新增星陨手雷、暗影长矛、熔岩之刃、等离子长枪、科幻手枪、弯月刀和科技核心，全部暂设白色品质。补齐衣柜预览、左右手持握及掉落模型；注册表统计包含全部十四个皮肤。

新增皮肤的解锁命令为 `/hlt skins unlock @s <类型> <ID>`，随后在 `/hlt skins` 的对应分类中装备。

| 名称 | 类型 | ID | 品质 |
| --- | --- | --- | --- |
| 星陨手雷 | grenade | astro_grenade | 蓝 |
| 暗影长矛 | revolver | dark_spear | 蓝 |
| 熔岩之刃 | knife | lava_blade | 蓝 |
| 等离子长枪 | revolver | plasma_lance_gun | 蓝 |
| 科幻手枪 | revolver | sci_fi_pistol | 蓝 |
| 弯月刀 | knife | scimitar | 蓝 |
| 科技核心 | grenade | tech_core | 蓝 |

原始模型留在 `tools/blockbench-skins/models/`，分类和持握锚点在 `tools/blockbench-skins/catalog.json`。
显示尺寸从翠影爪刃的实际网格和各上下文缩放参数推导，七款皮肤使用相同的整体长度。
重建模型与贴图：`pwsh -File tools/import_blockbench_skins.ps1`；客户端资源、翠影爪刃尺寸对比与七种显示上下文检查：
`./gradlew -I tools/client-smoke.gradle -PimportedSmoke runClient --no-daemon`（先运行 `./gradlew build --no-daemon`）。
截图输出到 `build/client-smoke-run/screenshots/imported-skins-*.png`。这七款目前为静态外观，使用底物原有的动作。

`1.0.44` 帽子接入上游显示外观拥有者解析，跟随 jeb 洗牌、易容、窃皮、变形与夺舍；虚拟帽子和真实佩戴底物共用观察者可见性、固定伪装隐藏与帽子显示配置。应隐藏的真实帽子不再回退绘制静态模型；允许观察者看到的隐身帽子按身体的 15% 透明度绘制。弹簧物理跟随显示选择，衣柜预览不会叠加已装备虚拟帽子。修复弹簧帽静态模型的非法 15° 旋转，资源自检改为验证原版允许的离散角度。

`1.0.43` 移除事件视界、弹簧帽、路障的上下浮动；弹簧帽头顶物理保留横向弹性并锁定垂直偏移为 0。`1.0.42` 皮肤注册改用独立目录 API v3；移除旧目录注入字段和抽取流程说明，保留衣柜、模型和特效功能。

`1.0.40` 路障皮肤改为紫色品质；原有橙色主题色与模型保持不变。

`1.0.39` 接入抽奖补齐 `1.1.26` 的品质 API，七款皮肤全部显式注册为 `SkinQuality.RED`（红）。衣柜和背包按服务端品质显示底色；主题色与特效配色独立保留。外部扩展可用 `.quality(SkinQuality.RED)` 自行指定，五档可选 `WHITE`、`BLUE`、`PURPLE`、`GOLD`、`RED`，旧注册默认白色。

`1.0.38` 翠影爪刃检视时空手侧向下收并略微内移，让出刀尖；上挑最快处加入轻微镜头跟随与回势，动作结束或打断时恢复。

`1.0.37` 修正翠影爪刃上挑、高位停留与回收前段的刀口方向：按原视频 0.6 秒的刀尖、刃根和刀背校准，
弯钩刀尖朝左上，凹形刃口朝上，左手对应镜像；回收时连续转腕恢复待机方向。
修正左手用固定角度补偿非对称弯钩导致的刀口翻反；回归检查覆盖真实刀尖、刃根、刀背及整段动画的左右手镜像。

`1.0.36` 按 `攻击动画.mp4` 的逐帧节奏重做翠影爪刃攻击：双手深下压、快速向右上挑切、
高位停顿、沿右侧落下再向内收回；持刀腕同步转向，让弯刃露在拳头内侧，空手暂时退出画面。
约 1.1 秒回到反握护势，完整保留参考片段 1.4 秒后才接原有检视，支持连续攻击打断。

`1.0.35` 按三段视频重新制作翠影爪刃的手臂关键帧：攻击先下压，再大幅挑向右上方，
高位保持约 0.25 秒后沿不同的弧线回收；刀保持反握，由整条手臂带动。
切刀与检视各自绕尾环转一圈，检视保持约 4.2 秒，可被新攻击/蓄力打断。
低位护势、空手配合与左右手镜像同步调整。详见 [动作参考与校验](docs/emerald-claw-animation.md)。

`1.0.34` 收紧翠影爪刃第一人称双臂的肩位、前伸与挥切幅度，并按视角俯仰补偿手臂落点；
低头时持刀手和空手靠近身体，待机、上挑切与检视的画面位置也同步调整。

`1.0.33` 重新校准翠影爪刃的第一人称手臂锚点与刀具角度，手臂固定在镜头中，不再受玩家身体朝向和步行动画牵动；
切刀、上挑切、绕环及约 4 秒检视按参考视频调整。当 FirstPerson Model 2.7.1 的功能开启时，
自动隐藏其额外绘制的手臂、袖子、护甲手臂与手持物；这项兼容会覆盖后续使用 Player Animator 自定义第一人称姿势的皮肤。

`1.0.32` 将上游假刀 `noellesroles:fake_knife` 和假球棒 `noellesroles:fake_bat` 纳入刀、球棒皮肤的适用物品；
衣柜装备后，持握这些假物品也会显示对应皮肤及持握动画。假物品原有的伤害与使用规则保持不变。

`1.0.31` 按三段参考视频重做 **翠影爪刃** 动作：切刀时从右侧抬手、绕尾环翻转并接回低位反握；
攻击改为短促的右上挑切和回收，随后翻刀至掌前检视，稳定展示约 4 秒再复位。
新动作在左右手及第一、第三人称共用同一时间轴；第一人称空着的另一只手在下沿配合，
检视仍可被再次攻击或蓄力打断。

`1.0.30` 将 **翠影爪刃** 改为原版风格的方块像素模型：弯钩刀刃、三处指槽、深灰握柄和空心尾环沿用原轮廓，改用台阶形体块与 32×32 像素画图集；衣柜和手持共用同一几何，原有动作和握点保留。

`1.0.29` 将 **翠影爪刃** 的第一人称待机手臂收至屏幕右下沿，形成约 20° 的斜向蓄势姿态；蓄力时后收，出手瞬间沿原反握方向前刺。

`1.0.28` 根据游戏内实际截图校正 **翠影爪刃** 的第一人称反握角度、低位构图与前刺位移；
刀刃在预备时斜向前方，攻击时手腕短促前送，正握检视时刀身抬起展示。

`1.0.27` 重做 **翠影爪刃** 持握与攻击：中下方反握预备，手臂仅在下沿露出，反握前刺后
换成正握，绕尾环转一圈，再翻腕检视约 3 秒，平滑回到反握。检视可被再次攻击或蓄力打断。

`1.0.25` 重做 **翠影爪刃**：把参考图按 `-57°` 旋转校正后逐行重新测量，模型从 743 个碎构件
压到 229 个——刃口斜切面 / 刃体 / 刃背棱三层盒子**共用同一条绝对 u 轴**，所以绿刃是一条
连续渐变（刃口近乎发白 → 刃身翠绿 → 刃背深青 → 最外侧一道亮绿棱线），而不是十几块色阶；
尾环改为 40 段带径向渐变的环（内侧薄荷、外侧深绿）并按原版约定挖空环孔，握柄补上三处指槽、
碳纹面、外缘细齿条与下缘圆瓣。攻击补齐「蓄势 → 突刺 → 拉割 → 带刀 → 反向回摆 → 绕指转环 → 收势」
七段（20 tick），并修正刀身旋转的**不动点**：旧代码 `12.2/16 - .5` 把拳心写到了画布外的
(4.2, -0.4)，刀其实一直在绕空甩。命中瞬间新增 `habitrain_skins:emerald_shard` 自发光碎晶，
非致命刀伤走 `ServerLivingEntityEvents.AFTER_DAMAGE`、致命刀杀走 `recordPlayerKill` 注入，
两条路径同 tick 去重。用 `tools/generate_emerald_claw_assets.py` 重新生成资源，
用 `tools/preview_emerald_claw.py` 按原版投影/UV 规则离线渲染并输出对照图与完整攻击帧带。
衣柜或指令使用 `knife emerald_claw`。

`1.0.23` 新增参考图造型的 3D 翠影爪刃：弯钩绿刃、指槽握柄、空心尾环、攻击动画和命中绿粒子。

`1.0.21` 重做 **苍星织梦** 举刀：参考原版 SPEAR，拿起时单臂举至肩上，使用时抬至头侧；
空手保留自然动作，第一人称适配长杖构图。晶核与双星轨在拿起时渐升至基础转速的 2.5 倍，
蓄力时升至 6 倍，收势时平滑降回 2.5 倍；逐 tick 积分角度，避免加减速时跳角或反转。

`1.0.20` 更新 **苍星织梦**：拿起即抬杖，左右臂镜像护势，举杖蓄势、近身挥击与平滑收势；
修正双臂同向偏斜与原版挥手造成的肩位残留，空挥与蓄力松开共用近战动作。

`1.0.19` 新增球棒皮肤 **法式硬通货**（`bat/baguette`）：3D 法国长棍面包，金黄烤壳、
五道斜切口、实心面包芯；有效击打玩家时依次进入五层破损，连同完整状态共六种模型。
最后一层继续正常使用，外观破损不会修改伤害、耐久、数量、蓄力或冷却。

`1.0.18` 修复正式客户端启动时 `AstralBodyMixin` 找不到 `defineSynchedData` 的崩溃，
同时修复血粒子 tick、尸体保存/读取、击杀和血迹生成的正式环境方法映射。
编译需要 `../哈比列车api/libs/star_rail_express-4.3.0-dev.jar` 提供上游类层级（不打包到发行版）。
运行 `./gradlew -I tools/verify-release-mixins.gradle build --no-daemon` 可额外将发行 jar 的八个注入点
与上游 `star_rail_express-4.3.0.jar` 的真实方法及调用指令比对，防止仅开发环境测试通过。

**哈比列车**（StarRailExpress）的官方皮肤扩展包，为 **哈比列车抽奖补齐**
（mod id `habitrain_lottery`，本包基于 **1.1.27**：皮肤 API **v3** + 皮肤特效 API **v1**）提供七件
可在衣柜装备、带完整动效的正式皮肤。

| 类型 | ID | 名称 | 主题色（非品质） | 内容 |
| --- | --- | --- | --- | --- |
| `bat` | `baguette` | 法式硬通货 | `0xFFE8B25C` 麦金 | 3D 法棍、手持掉屑、落地碎屑、五层渐进破损与实心断口 |
| `knife` | `astral_wand` | 苍星织梦 | `0xFF8CDEFF` 冰蓝 | 127 构件魔法棒：浮空晶核与双星轨、持握星尘、举刀聚能法阵、确认击杀星环 |
| `knife` | `emerald_claw` | 翠影爪刃 | `0xFF34E29C` 翠绿 | 像素方块爪子刀：弯钩绿刃、三处指槽的深灰握柄、空心尾环、大幅上挑切、绕指转环与四秒检视、命中迸发碎晶（见 [第 11 节](#11-翠影爪刃knifeemerald_claw)） |
| `grenade` | `black_hole` | 事件视界 | `0xFF9B5CFF` | 3D 黑洞手雷：模型动效 + 飞行拖尾 + 三段式爆炸特效（见 [第 6 节](#6-3d-黑洞手雷grenadeblack_hole)） |
| `hat` | `spring_hat` | 弹簧帽 | `0xFFAAAAFF` | 头顶弹簧：非盔甲底物 + 自研头顶渲染接管 + 逐实体弹簧-阻尼物理（见 [第 7 节](#7-弹簧帽hatspring_hat)） |
| `hat` | `traffic_cone` | 路障 | `0xFFFF8B3D` 橙色 | 像素四棱锥帽：橙色锥体、两圈暖白警示带、橙色方底座与深色橡胶底边，随头部转动 |
| `revolver` | `deagle` | 沙漠之鹰 | `0xFFC2C6CA` 银灰色 | MCS2 原始模型、骨骼动画与近/远枪声（见 [第 8 节](#8-沙漠之鹰枪皮revolverdeagle)） |

- **运行环境**：Minecraft **1.21.1**、Fabric Loader ≥ 0.18.1、Java 21、Fabric API。
- **硬依赖**：`habitrain_lottery` **≥ 1.1.27**（提供独立皮肤目录、品质与特效 API）。
  游玩时客户端与服务端都要装同一版本。
- **可选依赖**：`starrailexpress`（哈比列车本体）、`habitrain_core`——
  它们提供被换肤的物品与游戏模式本身。
- 本包**自带 namespace `habitrain_skins`**：所有模型、贴图、粒子、语言文件都在自己的命名空间下。

> 皮肤由「注册（外观 + 副作用）」与「资源（模型 / 贴图 / 语言）」两部分组成。
> 本包把两部分都放在自己的命名空间里，卸载后不会在整合包里留下任何无效条目。

---

## 1. 安装与发放

1. 把 `habitrain_skins-<版本>.jar` 放进客户端与服务端的 `mods/`；
2. 同时确认 `habitrain_lottery` ≥ 1.1.27 已安装；
3. 管理员通过指令解锁皮肤，玩家在衣柜中装备：

   ```text
   /hlt skins unlock <玩家> grenade black_hole
   /hlt skins unlock <玩家> hat spring_hat
   /hlt skins unlock <玩家> hat traffic_cone
   /hlt skins unlock <玩家> revolver deagle
   /hlt skins unlock <玩家> knife astral_wand
   ```

4. 在衣柜装备弹簧帽或路障后，它会直接显示在玩家头上，**不再要求**额外领取或佩戴底物物品。
   `habitrain_skins:spring_hat` 仍保留在创造模式「战斗」页，供物品/兼容性测试使用。

---

## 2. 指令

### 2.1 本模组自带（只读查询）

```text
/habitrain_skins list                列出所有通过皮肤 API 注册的皮肤（类型/ID/颜色/品质/模型）
/habitrain_skins stats               打印 API 版本与数量统计
/habitrain_skins own                 列出本包的皮肤及其解析出的模型（含手持变体）
/habitrain_skins model <type> <id> [in_hand]
                                     打印某个皮肤解析出的模型 ID
```

### 2.2 玩家皮肤管理（由依赖模组提供）

`/hlt`（全名 `/habitrain_lottery`，两者等价）的管理子命令默认需要 **OP 等级 2**；所有玩家均可打开衣柜：

| 指令 | 作用 |
| --- | --- |
| `/hlt skins` | 打开皮肤衣柜（所有玩家都可用） |
| `/hlt skins reregister` | 重新运行所有皮肤入口点，并如实报告结果 |
| `/hlt skins unlock <玩家> <类型> <皮肤ID>` | 解锁皮肤（类型与 ID 支持 Tab 补全） |
| `/hlt skins lock <玩家> <类型> <皮肤ID>` | 撤销解锁并清掉已装备状态 |

> ⚠️ 不要绕过依赖模组直接写 SRE 的皮肤解锁数据：世界存档（`PlayerLotteryStore`）才是权威，
> 裸写入在接管生效时会被拦截或随后被覆盖，典型症状是「当场能看到、重启后消失」。

---

## 3. 目录结构

```text
皮肤mod/
├─ build.gradle / settings.gradle / gradle.properties   # Loom 工程（与抽奖补齐同一套版本参数）
├─ gradlew / gradlew.bat / gradle/wrapper/              # Gradle 9.6.1 wrapper
├─ libs/habitrain_lottery-1.1.27.jar                    # 依赖的 API 提供者（编译用；运行时玩家也要装）
├─ tools/generate_black_hole_assets.py                  # 黑洞手雷的模型/贴图生成脚本（纯标准库）
├─ tools/preview_black_hole_model.py                    # 黑洞手雷离线模型预览
├─ tools/generate_spring_hat_assets.py                  # 弹簧帽的模型/贴图生成脚本（纯标准库）
├─ tools/preview_spring_hat.py                          # 弹簧帽离线预览：物品模型 + 戴在头上 + 物理偏移
├─ tools/import_deagle.py                              # 沙鹰原始模型、动画、贴图与枪声移植
├─ tools/import_usp_s.py                               # USP-S 移植与两款枪皮共用的网格转换
├─ README.md                                            # 本文档
└─ src/main/
   ├─ java/com/mike/habitrainskins/
   │  ├─ HabitrainSkinsMod.java            # main 入口点：弹簧帽底物物品 + 黑洞粒子类型 + /habitrain_skins 指令
   │  ├─ HabitrainSkinsItems.java          # 物品注册：habitrain_skins:spring_hat（非盔甲的 Equipable 底物）
   │  ├─ item/SpringHatItem.java           # 弹簧帽底物物品（为什么不能是 ArmorItem，见该文件注释）
   │  ├─ HabitrainSkinsRegistrar.java      # 皮肤注册入口点（调用下面三个皮肤）
   │  ├─ BlackHoleGrenadeSkin.java         # 皮肤 1：3D 黑洞手雷（外观 + 物品限制 + 动效 + 特效）
   │  ├─ SpringHatSkin.java                # 皮肤 2：弹簧帽（外观 + 底物绑定 + 非头顶轻微动效）
   │  ├─ DeaglePistolSkin.java         # 皮肤 3：MCS2 沙漠之鹰枪皮
   │  ├─ HabitrainSkinsSounds.java          # USP-S/沙鹰开枪声音事件（两端注册）
   │  ├─ HabitrainSkinsRegistry.java       # 只读查询封装
   │  ├─ effect/BlackHoleParticles.java    # 自定义粒子类型（两端注册）
   │  ├─ effect/BlackHoleImpact.java       # 命中特效：音效 + 发一个“导演”粒子（服务端）
   │  ├─ network/SpringHatVisibility.java  # 服务端权威装备状态 → 全客户端同步
   │  ├─ client/HabitrainSkinsClient.java  # client 入口点：粒子工厂 + 拖尾 + 弹簧帽渲染层/物理
   │  ├─ client/BlackHoleCoreParticle.java # 爆炸核心/导演粒子（正对镜头 + 时间轴）
   │  ├─ client/BlackHoleDiskParticle.java # 吸积盘粒子（平放、绕自身法线自转）
   │  ├─ client/BlackHoleTrail.java        # 飞行拖尾（纯客户端）
   │  ├─ client/usp/UspAnimation.java # USP-S/沙鹰共用的逐玩家视觉状态机
   │  ├─ client/usp/UspPistolModels.java # 两款枪皮的完整网格与图集烘焙
   │  ├─ client/spring/SpringHatGeometry.java  # 弹簧帽几何常量 + 方盒发射器
   │  ├─ client/spring/SpringHatPhysics.java   # 逐实体弹簧-阻尼物理（客户端 tick 驱动）
   │  ├─ client/spring/SpringHatRenderer.java  # 实时几何：会弯会伸缩的线圈 + 顶端绿苹果
   │  ├─ client/spring/SpringHatClientState.java # 客户端可见玩家集合 + 虚拟帽子堆叠
   │  ├─ client/spring/SpringHatPlayerLayer.java # 不占头盔槽的玩家头部渲染层
   │  ├─ mixin/client/CustomHeadLayerMixin.java # 接管头顶渲染（@WrapOperation）
   │  └─ command/HabitrainSkinsCommand.java     # 只读查询指令
   └─ resources/
      ├─ fabric.mod.json                 # 入口点声明 + 皮肤/特效 API 版本声明 + 客户端 mixin 配置
      ├─ habitrain_skins.client.mixins.json   # 客户端 mixin 配置
      ├─ data/habitrain_lottery/tags/item/skin_items/hat.json  # 帽子底物标签
      └─ assets/habitrain_skins/         # 本包自己的命名空间（模型 / 贴图 / 粒子 / 语言）
         ├─ models/item/spring_hat.json            # 默认外观：GUI 屏障图标，头顶不显示装饰
         ├─ models/item/skins/hat/spring_hat.json  # 皮肤模型（脚本生成）
         ├─ models/item/skins/grenade/black_hole{,_in_hand}.json  # 皮肤模型（脚本生成）
         ├─ models/item/skins/revolver/deagle{,_in_hand}.json # 沙鹰基础/手持模型
         ├─ geometry/deagle.json                                  # 沙鹰原始骨骼与完整视觉动画
         ├─ sounds/item/deagle_shoot{,_3p}.ogg                     # 原始近/远距离 Vorbis OGG
         ├─ particles/                              # 黑洞粒子定义
         ├─ lang/zh_cn.json / lang/en_us.json       # 名称与简介
         └─ textures/                               # 物品贴图 + 粒子贴图
```

---

## 4. 皮肤是怎么挂上去的

依赖模组在初始化时用 FabricLoader 读取**所有**模组的 `habitrain_lottery_skins` 入口点
（= `HabiSkinApi.ENTRYPOINT`），**按提供者 mod id 排序**后依次调用 `registerSkins()`，
因此同一整合包里所有扩展模组的注册顺序在客户端与服务端完全一致。

本包的注册入口点是 `HabitrainSkinsRegistrar`，它只做声明式注册：

```java
public final class HabitrainSkinsRegistrar implements SkinRegistrar {
    @Override
    public void registerSkins() {
        BlackHoleGrenadeSkin.register();
        SpringHatSkin.register();
        TrafficConeSkin.register();
        DeaglePistolSkin.register();
        AstralWandSkin.register();
        EmeraldClawSkin.register();
        BaguetteSkin.register();
    }
}
```

几条必须遵守的约束：

- `registerSkins()` 在**物理客户端与物理服务端各执行一次**，里面**不要**读世界/配置/玩家数据，
  两端必须产出**完全相同**的注册序列（否则皮肤整数 ID 会串号）；
- 注册是**按扩展事务化**的：本入口点抛异常时，本次已注册的皮肤与特效会被整体回滚并记录日志，
  其余扩展照常加载；修好后管理员可用 `/hlt skins reregister` 重跑，无需重启；
- 飞行拖尾这类纯客户端钩子注册在 client 入口点（`client/HabitrainSkinsClient`），
  这样公共代码完全不需要引用客户端类型，专用服务端不会因为加载本包而报错。

### 4.1 皮肤清单

| 类型 | ID | 主题色（非品质） | 品质 | 模型 |
| --- | --- | --- | --- | --- |
| `grenade` | `black_hole` | `0xFF9B5CFF` | `RED` | `habitrain_skins:item/skins/grenade/black_hole` |
| `hat` | `spring_hat` | `0xFFAAAAFF` | `RED` | `habitrain_skins:item/skins/hat/spring_hat` |
| `hat` | `traffic_cone` | `0xFFFF8B3D` | `PURPLE` | `habitrain_skins:item/skins/hat/traffic_cone` |
| `revolver` | `deagle` | `0xFFC2C6CA` 银灰色 | `RED` | `habitrain_skins:item/skins/revolver/deagle` |
| `knife` | `astral_wand` | `0xFF8CDEFF` | `RED` | `habitrain_skins:item/skins/knife/astral_wand` |
| `knife` | `emerald_claw` | `0xFF34E29C` | `RED` | `habitrain_skins:item/skins/knife/emerald_claw` |
| `bat` | `baguette` | `0xFFE8B25C` | `RED` | `habitrain_skins:item/skins/bat/baguette` |

目录只保存扩展通过 API 注册的外观；解锁状态由依赖模组的玩家存档管理，
本包不读取配置，也不向 Mod Menu 添加皮肤选项。

### 4.2 语言键

```json
{
  "skin.habitrain_lottery.grenade.black_hole": "事件视界",
  "skin.habitrain_lottery.hat.spring_hat": "弹簧帽",
  "screen.sre.skins.grenade.black_hole.name": "事件视界",
  "screen.sre.skins.grenade.black_hole.desc": "3D 黑洞手雷皮肤：……"
}
```

- 新键是 `skin.habitrain_lottery.<type>.<id>`；衣柜查不到时会回退 v1/SRE 旧键
  `screen.sre.skins.<type>.<id>.name`（tooltip 还会带 `.desc`）。本包**两套键都提供**；
- `<type>` 是 `knife` / `revolver` / `bat` / `grenade` / `hat`（**枪是 `revolver`，不是 `gun`**）；
- 两个键都没有时衣柜显示原始 ID（如 `black_hole`），不会崩。

---

## 5. 美术资源全部由脚本生成

四个皮肤资源都不是手绘，而是 `tools/` 下的脚本用**纯标准库**（`zlib` + `struct` 手写 PNG，
不依赖 Pillow）程序化生成的，改完重跑即可复现：

```bash
python tools/generate_black_hole_assets.py    # 黑洞手雷：模型 JSON + 物品贴图 + 粒子贴图
python tools/generate_spring_hat_assets.py    # 弹簧帽：模型 JSON + 16×16 色板图集
```

离线预览（不开游戏就能检查形状与形变）：

```bash
python tools/preview_black_hole_model.py      # -> build/preview/black_hole_model.png（3 个视角）
python tools/preview_spring_hat.py            # -> build/preview/spring_hat.png（物品模型 + 戴在头上 + 物理偏移）
```

`preview_black_hole_model.py` 按原版规则做正交投影 + 平面着色 + cutout 采样；
`preview_spring_hat.py` 用**同一套参数**的 Python 复刻 Java 侧的实时几何，
并打印物理参数自检（自然频率 / 阻尼比 / 各速度下的稳态拖尾量）。

---

## 6. 3D 黑洞手雷（`grenade/black_hole`）

`grenade/black_hole`（名称「事件视界」）用上了皮肤特效 API v1 的完整能力。
代码分布在 `BlackHoleGrenadeSkin`（注册）、`effect/`（服务端特效与粒子类型）、
`client/`（客户端粒子与拖尾）。

### 6.1 注册代码

```java
// ① 外观：皮肤 API v3
HabiSkinApi.register(SkinDefinition.builder("grenade", "black_hole", 0xFF9B5CFF)
        .quality(SkinQuality.RED)
        .model("habitrain_skins", "item/skins/grenade/black_hole")
        .build());

// ② 只装到普通手雷上（grenade 类型默认还覆盖粘性雷/滞时雷）
SkinEffects.restrictToItems("grenade", "black_hole",
        ResourceLocation.parse("trainmurdermystery:grenade"),
        ResourceLocation.parse("starrailexpress:grenade"),
        ResourceLocation.parse("wathe:grenade"));

// ③ 模型动效：匀速自转 + 进动 + 呼吸缩放，全是时间的连续周期函数
SkinEffects.registerAnimation("grenade", "black_hole", SkinAnimation.builder()
        .spin(SkinAnimation.SpinAxis.Y, 3.0F)   // 平时 0.15 圈/秒
        .thrownSpinMultiplier(6.0F)             // 抛出后约 1 秒一圈
        .wobble(6.0F, 90.0F)
        .pulse(0.05F, 45.0F)
        .build());

// ④ 命中特效（服务端）：接管原版爆炸粒子，由本包自己演出
SkinEffects.registerImpact("grenade", "black_hole", BlackHoleImpact::onImpact);

// ⑤ 飞行拖尾：注册在 client 入口点（公共代码因此不需要引用任何客户端类型）
SkinEffects.registerTrail("grenade", "black_hole", BlackHoleTrail::spawn);
```

顺序有意义：**先注册 `SkinDefinition`，再挂特效**——特效注册时会检查皮肤是否已存在，
先挂特效只会得到一条「尚未注册」的提示日志。

### 6.2 资源与模型约定

```text
assets/habitrain_skins/models/item/skins/grenade/black_hole.json          # 基础模型（GUI/地面/展示框）
assets/habitrain_skins/models/item/skins/grenade/black_hole_in_hand.json  # 手持模型
assets/habitrain_skins/textures/item/skins/grenade/black_hole_disk.png    # 吸积盘（16×16，剪影挖空）
assets/habitrain_skins/textures/item/skins/grenade/black_hole_horizon.png # 事件视界（16×16）
assets/habitrain_skins/textures/particle/black_hole_disk.png              # 爆炸：吸积盘粒子（32×32）
assets/habitrain_skins/textures/particle/black_hole_core.png              # 爆炸：核心粒子（32×32）
```

模型约定（决定了动效在所有上下文里都对）：

- 几何体是**平放**的：吸积盘位于 XZ 平面、法线是模型 +Y，倾斜角度交给 `display` 里绕 X 的 **58°**；
  于是特效 API 的「绕 Y 自转」在任何上下文（GUI / 手持 / 地面 / 飞行）都等于**绕吸积盘法线自转**；
- 模型关于 `(8,8,8)` 严格对称，因此三种显示变换都不会偏心；
- 手持上下文用 `rotation [0, 0, ±62]`：JOML 的 `rotationXYZ` 是**外旋**语义
  （先 Z 后 Y 再 X，已用 joml 1.10.5 实测），纯 Z 旋转 62° 恰好等于「原版手持视角再偏 28°」，
  所以手上看到的是一块倾斜的盘而不是一条线；平移沿用原版 handheld/generated 数值；
- 事件视界是「方块 + 绕 Y 旋转 45° 的同一方块」＝八棱柱：绕 X/Z 再转 45° 会让棱角变成尖刺，
  正视角会看到一个星形（离线预览可直接验证）；
- 吸积盘薄板**只保留上下面**：保留侧面的话四个边会在物品上画出一个发光方框；
- 贴图统一 **16×16**、UV 直接按像素写，规避大图集 UV 归一化的坑；物品模型走原版 cutout，
  因此物品贴图的 alpha 只有 0/255（柔和半透明只用在粒子贴图上）。

### 6.3 爆炸特效时间轴（46 tick ≈ 2.3 秒）

| tick | 阶段 | 表现 |
| --- | --- | --- |
| 0–6 | 塌缩 | 一次亮闪；两圈暗物质/反向传送门粒子向爆心收拢；视界从 2.35 倍缩到 1.0 倍 |
| 6–30 | 事件视界 | 三层吸积盘绕自身法线自转（先快后慢；相位取角速度的**积分**，所以减速处也是连续的一阶曲线）；电火花/灵魂火/末地烛沿盘面旋进 |
| 30–46 | 释放 | 视界扩张到 2.25 倍并淡出；28 点水平冲击环 + 发光余波；少量烟雾余韵 |

- 服务端只发**一个**粒子（“导演”），吸积盘/火花/冲击环全部由客户端本地生成：
  只有一个粒子走网络，动画不会被丢包或延迟拉出接缝，也几乎不占带宽；
- 音效全部是原版音效：`PORTAL_TRIGGER` + `RESPAWN_ANCHOR_DEPLETE`（塌缩），
  30 tick 后 `WARDEN_SONIC_BOOM`（释放）；原版手雷爆炸音效保持播放；
- 伤害、击杀判定、击杀收益、冷却**完全不变**——特效 API 只接管视觉。

### 6.4 验收要点

1. 装备后：手雷图标与手持都有缓慢自转 + 呼吸缩放，界面切换 / F3+T 重载资源包后**不跳帧**；
2. 丢出后转速明显加快（约 1 秒一圈），身后留下暗紫色拖尾；
3. 爆炸时原版烟雾/碎片粒子消失，出现「塌缩 → 事件视界 → 释放冲击环」的完整演出；
4. 伤害、击杀播报、击杀收益与原版一致；
5. 粘性雷 / 滞时雷**完全保持原版**（外观与爆炸都未被接管，因为 ② 限制了物品）；
6. 卸下 / 锁定皮肤后，手雷外观、飞行与爆炸都回到原版。

---

## 7. 弹簧帽（`hat/spring_hat`）

帽子是这套皮肤系统里最容易踩坑的一类，因为它**跨出了皮肤 API 的能力范围**：
依赖模组会保存“已装备 `hat` 皮肤”，但物品镜像只给背包中**已经存在**的底物写组件；
它不会创建底物，更不会强占头盔槽。衣柜预览会临时把预览堆叠放进 `HEAD`，所以旧实现会出现
“预览正常、世界第三人称完全没有”的错觉。本包现在以玩家存档中的装备选择为权威，单独同步并绘制帽子。

### 7.1 底物规则

1. `hat` 是**物品外观分类**，不接管上游的玩家头饰渲染；
2. 帽子的**底物**（拿到皮肤组件的物品）解析顺序：
   1. `SkinItems.bindItem(item, "hat")` 注册的、第一个仍存在的物品；
   2. 数据包标签 `habitrain_lottery:skin_items/hat` 里的第一个已安装物品；
   3. `minecraft:leather_helmet`；
3. 本包**两条路都做了**（API 绑定 + 数据包标签），两边都指向 `habitrain_skins:spring_hat`；
   `build.gradle` 的 `verifySkinAssets` 会在构建期检查标签里确实登记了这个 id：

   ```json
   {"replace": false, "values": [{"id": "habitrain_skins:spring_hat", "required": false}]}
   ```

### 7.2 ★ 底物必须是「非盔甲」的 `Equipable` 物品（最容易踩的坑）

原版 1.21.1 的 `CustomHeadLayer#render` 对头顶槽位分三类处理（本包按字节码逐条核对过）：

| 头顶物品 | 原版行为 | 皮肤模型会出现在头上吗 |
| --- | --- | --- |
| 头颅类 `BlockItem` | 走 `SkullBlockRenderer` 画头颅 | ❌ |
| `ArmorItem` 且槽位是 `HEAD` | **`if_acmpeq` 直接跳过**，交给 `HumanoidArmorLayer` 用护甲贴图画 | ❌ |
| 其它物品 | `ItemInHandRenderer.renderItem(..., ItemDisplayContext.HEAD, ...)` | ✅ |

所以：

- 默认回退的 `minecraft:leather_helmet` **是** `ArmorItem` —— 皮肤的物品模型**永远不会**出现在头顶，
  只会看到一顶原版皮革帽。这就是「帽子显示成皮革头盔」的真正原因（不只是“没绑底物”）；
- 正确的底物是像原版**雕刻南瓜**、或本包的 `SpringHatItem` 那样：
  `class YourHatItem extends Item implements Equipable`，`getEquipmentSlot()` 返回 `HEAD`。
  右键穿戴、装备音效、`HEAD` 槽位语义全都照旧，但头顶渲染归物品模型。

### 7.3 ★ 弹簧的物理：皮肤特效 API 覆盖不到的那一半

`SkinAnimation` 是**单一墙钟上的连续周期函数**，它拿不到“这个实体正在怎么动”，
所以做不出「走路拖尾 / 急停回弹 / 落地压缩」这类**依赖实体运动**的效果。本包自己补上了这一半：

| 部件 | 位置 | 职责 |
| --- | --- | --- |
| 物理 | `client/spring/SpringHatPhysics.java` | 逐实体（按 entity id）的**弹簧-阻尼谐振子**，客户端 tick 驱动 |
| 几何 | `client/spring/SpringHatRenderer.java` | 每帧重算线圈中心线，画成「会弯、会伸缩的螺旋 + 顶端绿苹果」 |
| 常量 | `client/spring/SpringHatGeometry.java` | 几何参数、色板 UV、方盒发射器 |
| 状态同步 | `network/SpringHatVisibility.java` | 服务端读取权威装备选择；仅在变化时同步给所有客户端 |
| 世界接线 | `client/spring/SpringHatPlayerLayer.java` | 独立玩家渲染层；无须占用头盔槽，自己与其他玩家都可见 |
| 实物兼容 | `mixin/client/CustomHeadLayerMixin.java` | 真正佩戴底物时接管原版调用；独立层会跳过以防重复绘制 |

物理模型（把顶端绿苹果的连接点当成质量 1 的质点，锚点是头顶）：

```text
a = -k·(q - rest) - c·q' + g        rest = 锚点 + (0, REST_LENGTH, 0)
k = ω²（ω = 18 rad/s ≈ 2.9 Hz）      c = 2ζω（ζ = 0.26）      g = 8 格/s²
```

**关键在 `rest` 会跟着玩家动**：锚点一移动，静止位置跟着移动，质点就在惯性与阻尼下被“甩”在后面。
于是所有表现都是这个方程的直接结果，没有任何手写动画曲线：

| 玩家动作 | 稳态拖尾 ‖d‖ = c·v/k |
| --- | --- |
| 潜行 1.3 格/s | 0.038 格（≈ 0.6 模型单位） |
| 走路 4.3 格/s | 0.124 格（≈ 2.0 单位） |
| 疾跑 5.6 格/s | 0.162 格（≈ 2.6 单位） |
| 落地冲击 | 被硬限位夹在 0.24 格（≈ 3.8 单位），表现为“弹簧压到底” |

几个刻意的设计决定：

- **在客户端 tick 里积分，不在渲染时积分**：渲染时拿到的 `PoseStack` 是相机相对的
  （衣柜预览里甚至是屏幕空间），在里面做世界系积分会被相机移动注入假加速度；
  而且衣柜的 3D 预览会临时改写本地玩家的朝向，渲染时取样会污染状态。
  渲染端只做「按 `partialTick` 插值 + 用头部姿态矩阵转进帽子局部坐标系」；
- **子步进**（4ms 一步，最多 8 步）：ω=18 时显式欧拉需要 h ≪ 2/ω≈0.11s，
  固定小子步让表现与帧率、卡顿无关；
- **硬限位**：位置夹在半径 0.24 格的球内并吸收外向速度分量，既不会把线圈拉穿，也正好是“压到底”的手感；
- **瞬移/重生/换维度**：锚点一步跳超过 4 格就整体归位，避免弹簧被拉成一条线。
  阈值特意取 4 格而不是 2 格 —— 哈比列车的列车在客户端一 tick 可能移动 1~2 格，
  那是**持续速度**而不是瞬移，应该被甩到限位（阈值太小会让坐车时弹簧彻底不动）；
- **高速载具**：坐列车飞驰时稳态拖尾会顶到 0.24 格的上限把弹簧压住，这是刻意的物理结果；
- **压低/下蹲**：锚点用 `getEyeY()`，所以下蹲时锚点会真的下降，帽子跟着弹一下；
- **卸下皮肤即清状态**；真正佩戴带组件的底物仍能单独走原版头顶路径，二者不会重复绘制；
- **婴儿 / 隐身实体交回原版**：婴儿的头部坐标系被 `CustomHeadLayer` 额外 translate/scale，
  “头顶在 y=+8”的前提不成立；隐形时也不该露出一顶帽子；
- **兜底**：mixin 配置里 `required=false`。万一将来版本差异导致注入失败，
  帽子仍会由原版按物品模型的 `display.head` 画成“静止弹簧 + 绿苹果”（可接受的降级），日志里有警告。

### 7.4 资源与「头顶落点」推导

```text
assets/habitrain_skins/models/item/spring_hat.json            # 默认外观图标：原版屏障；head 缩放为 0，不显示装饰
assets/habitrain_skins/models/item/skins/hat/spring_hat.json  # 静态物品模型（49 个元素：底座 + 凸台 + 42 段钢丝 + 五块苹果造型）
assets/habitrain_skins/textures/item/skins/hat/spring_hat.png # 16×16 色板图集
```

> `models/item/spring_hat.json` 必须存在：衣柜「默认外观」卡片直接渲染这件无皮肤组件的
> 底物。它在 GUI 中使用原版屏障图标，表示“不穿戴帽子装饰”；`display.head.scale=[0,0,0]`
> 让衣柜 3D 预览和真实头部保持空白。带 `hat/spring_hat` 组件的堆叠仍会被皮肤模型替换。

模型约定（决定了“戴在头上”对不对得上）：

- **坐标系**：帽子局部坐标是 **Y 轴朝上**、原点在头部模型枢轴（= 脖子）、单位 1/16 格；
  玩家头部是 8×8×8，所以**头顶在 y = +8**。底座底面也放在 `y = 8`，
  9×9 的底座已经比头宽一圈，无需嵌入头模，侧面不会再切进额头或皮肤第二层；
- **弹簧怎么拼**：螺旋只能由一串“沿切线的小方盒”拼出来。原版元素旋转只允许**单轴 ±45°**，
  所以每段的方位角都折算进 `(-45, 45]`：每加/减 90° 就把盒子的 x/z 尺寸互换
  （等于绕 Y 转 90°），这样 12 段/圈、每段 30° 就全都合法；
  `verifySkinAssets` 会再兜一层 ±45° 的构建期检查；
- **`display.head` 的由来（最容易错的一处）**：物品模型 JSON 的坐标必须落在 0..16，
  所以几何整体平移 `ITEM_OFFSET` 后在槽位里居中。但「戴在头上」时原版还有一条链：
  `CustomHeadLayer#translateToHead`（`translate(0,-0.25,0)` → `Ry(180)` →
  `scale(0.625,-0.625,-0.625)`）之后才调 `ItemRenderer#render`。那条链作用在
  **单位 = 1 格（= 16 单位）、+Y 朝下**的头部局部坐标系上，于是：

  ```text
  head_local_y = -0.625 * (scale*(model_y/16 - 0.5) + translation.y/16) - 0.25
  期望值       = -(model_y - ITEM_OFFSET)/16
  => scale = 1/0.625 = 1.6，translation.y = 16*(0.4 - ITEM_OFFSET/10)
  rotation = [0,0,0]   （写 [0,0,180] 会把模型 Y 再翻一次 → 帽子上下颠倒）
  ```

  这三个数缺一不可：只改 `translation.y`、`scale` 留 1、或 `rotation` 写 180°，
  帽子都会只有设计尺寸的 0.625 并且整顶沉进玩家身体里（**完全看不见**，但衣柜 2D 图标正常）。
  修好后**兜底的静态头顶渲染**与 **Java 实时几何**落点完全一致；
- **实时几何的单位**：`SpringHatRenderer` 在发射前 push 一次补偿姿态
  （`translate(0,-0.4,0)` + `scale(0.1,-0.1,0.1)`），把上面那条链的 0.625/0.25 抵消掉，
  之后 `SpringHatGeometry` 的 1/16 格 + Y 朝上单位才成立；世界位移也用同一个 pose 的
  3×3 取逆换算（不要再手工乘 16）。`display.head` 的那套数字与这三个常量是同一套推导；
- **绿苹果建模**：果肉用“窄底层 + 宽主体 + 窄肩部”三块重叠方盒形成像素苹果轮廓，
  再加棕色果梗和一片侧叶；实时几何会让这五块零件跟随弹簧轴线一起倾斜；
- **贴图**：16×16，模型 JSON 里的 UV 写像素（0..16，由模型烘焙器归一化）；
  Java 侧实时几何**必须自己乘 1/16**（`SpringHatGeometry.PIXEL`），因为
  `entityCutoutNoCull` 直接绑定贴图，顶点 UV 只能是 0..1 —— 漏了这一步每个面都会把
  色板平铺 4×4 遍。黄铜、钢丝、绿苹果、果梗与叶片的色板矩形定义在 `ATLAS` 里，
  Java 侧 `SpringHatGeometry` 复用同一组数值 ——
  **改动时必须三处一起改**（`generate_spring_hat_assets.py`、`preview_spring_hat.py`、
  `SpringHatGeometry.java`），`display.head` 的推导则与 `SpringHatRenderer` 的两个
  姿态常量联动。

### 7.5 验收要点

1. 用 `/hlt skins unlock @s hat spring_hat` 解锁、在衣柜里装备；不需要领取底物，也不占头盔槽；
2. 保持头部槽为空或正常佩戴其它头盔，弹簧帽都应显示；
3. 第三人称：走路时弹簧被甩在身后，停下时来回摆几下再收住，起跳下沉、落地被压短；
4. 其它玩家视角看到的位移方向正确（物理是各客户端本地算的，但输入是同一个实体运动）；
5. 衣柜 3D 预览里帽子同样戴在头上并会随你的动作摆动（预览用的是同一个渲染路径）；
6. 在衣柜恢复默认：帽子消失，物理状态随即清理；若手动佩戴底物，则仍按其实物组件走兼容路径；
7. 婴儿 / 隐身实体、以及未安装本包的客户端：不报错、不崩、行为与原版一致。

---

## 8. 沙漠之鹰枪皮（`revolver/deagle`）

素材来自 `临时/mcs2_gunpack-1.0.6.jar` 中的原版 `cs_deagle`，使用与 USP-S 相同的 `local_mesh` 转换、骨骼插值、玩家手臂渲染和图集烘焙路径。
完整保留 84 根骨骼、2,084 个模型面、原始贴图与 15 段视觉动画。UV 使用原模型声明的 64 单位坐标，贴图实际分辨率为 256×256。
未装备的战术导轨与隐藏膛内弹药不显示；第一人称手臂使用玩家自己的皮肤。物品栏、掉落物和衣柜使用同一个完整枪械模型。

拔枪、射击后坐、展示换弹、检视、行走与奔跑均使用原包轨道。`I` 检视、`R` 展示换弹与 USP-S 共用按键；实际开火仍由上游手枪与其射击包驱动。
近距离与远距离分别使用原包的立体声和单声道枪声，尊重每把枪的皮肤声音开关。模型动画、弹壳和枪口闪光均为客户端视觉效果。
衣柜预览与实际玩家状态分开，切换 USP-S/沙鹰时会重置拔枪动画；不引入 TaCZ/Forge 运行依赖，也不修改伤害、弹药或冷却。

```text
/hlt skins unlock <玩家> revolver deagle
```

资源维护（Java 21+，同 USP-S 的 Python 转换工具）：

```bash
python tools/import_deagle.py
```

该工具仅读取沙鹰的模型、动画、显示元数据、贴图及两份开枪声，不执行枪包脚本。源资源校验值保存在 `geometry/deagle.json` 中。

---

## 9. 构建与发布

```bash
cd 皮肤mod
./gradlew clean build --no-daemon
```

产物：`build/libs/habitrain_skins-<版本>.jar`。

`build` 会先跑 `verifySkinAssets` 自检，检查：

1. 全部物品模型 JSON 能否解析、元素坐标是否越界（0..16）；
2. `rotation.angle` 是否超出原版上限 ±45°；
3. 每个面引用的 `#texture` 变量是否声明、引用的 PNG 是否存在且是合法 PNG（含粒子贴图）；
4. 两套皮肤资源是否**成套**存在（缺一个衣柜就会显示「缺少资源」）；
5. `skin_items/hat.json` 是否登记了 `habitrain_skins:spring_hat`；
6. `habitrain_skins.client.mixins.json` 是否存在并登记了 `CustomHeadLayerMixin`；
7. 按原版调用链**验算 `display.head` 的头顶落点**（底座底面 / 苹果梗顶面必须落在设计锚点上）。

JUnit 另检查手枪左右手的握把落点和枪口方向、手枪变体绑定，以及完整换弹周期的关键阶段和连续性。

这几项都是**只在游戏里才会暴露**的错误，所以在构建期直接卡住。

`assemble` 还会通过 `copyReleaseJar` 任务把发布 JAR 自动复制到工作区的 `临时/` 目录。

---

## 10. 常见问题排查

| 现象 | 原因 / 处理 |
| --- | --- |
| 衣柜里看不到新皮肤 | 先确认服务器已同步目录（`/hlt skins` 打开衣柜）；本包必须**两端都装**。 |
| 衣柜显示「缺少资源」且不能装备 | 模型没烘焙出来：没写 `model(...)`、路径写错、或资源没进 JAR。日志会有一条 WARN 指出具体 `type/id` 与模型 id。 |
| 名称显示成原始 ID（如 `black_hole`） | 语言键写错：枪要用 `revolver` 而不是 `gun`；ID 必须小写；键名是 `skin.habitrain_lottery.<type>.<id>`（旧键 `screen.sre.skins...` 仍兼容）。 |
| API 注册失败或皮肤缺失 | ① 服务器没有安装本包或依赖版本过低；② 入口点注册失败；③ 客户端与服务端版本不一致。检查日志中的 API 版本提示。 |
| 皮肤串号 / 显示成别的皮肤 | 客户端与服务端的皮肤集合不一致：检查两端模组版本是否相同、是否有一端漏装。切勿在 `registerSkins()` 里做条件注册（例如按配置/按世界决定注册哪些）。 |
| 帽子显示成皮革头盔 | 底物没绑对：`hat` 回退到了 `minecraft:leather_helmet`，而它是 `ArmorItem`，原版会交给护甲层渲染，皮肤模型永远画不到头上。用 `SkinItems.bindItem(...)` 或 `skin_items/hat` 标签绑一个**非盔甲的 `Equipable`** 物品（见 7.2）。 |
| 帽子戴上了但完全不显示 | ① 底物是 `ArmorItem`（见上一条）；② `habitrain_skins.client.mixins.json` 没被 `fabric.mod.json` 的 `mixins` 引用，或没登记 `CustomHeadLayerMixin`，或注入失败（`required=false` 时只会在日志里留一条 WARNING，此时会退化成“一圈不动的弹簧”）；③ **踩过的大坑**：`display.head` 或 `SpringHatRenderer` 的补偿姿态按“pose 单位 = 1/16 格”来算 —— 真实单位是 1 格，几何会被放大 16 倍并落到玩家身体里/地面以下，表现就是“装备后没任何反应”（衣柜 2D 图标仍正常）。见 7.4。 |
| 衣柜预览正常，回到世界第三人称完全不显示 | 旧版把世界渲染错误地绑定到 `HEAD` 槽里的底物物品；1.0.8 起改为同步玩家的权威装备选择并由独立玩家层渲染，不再需要 `/give` 或手动佩戴。确认客户端与服务端都更新到同一版本。 |
| 衣柜「默认外观」卡片不是屏障或默认时头上还有装饰 | 检查 `models/item/spring_hat.json` 是否使用 `minecraft:item/barrier`，并保留 `display.head.scale=[0,0,0]`。带皮肤组件时才应切换到弹簧帽模型。 |
| 帽子显示但完全不动 | 物理只在客户端跑：确认客户端已装本包、`SpringHatPhysics.register()` 已执行，并确认服务端同步的装备状态是 `hat/spring_hat`。手动佩戴实物底物时则检查其皮肤组件。 |
| 弹簧摆动幅度过大/过小 | 调 `SpringHatPhysics` 的 `OMEGA`（刚度 → 频率）与 `ZETA`（阻尼比 → 收敛快慢），或 `MAX_OFFSET`（硬限位）。改完可以用 `python tools/preview_spring_hat.py` 打印稳态拖尾量并看离线形变图。 |
| 弹簧的位置/大小不对 | 几何参数在 `generate_spring_hat_assets.py`、`preview_spring_hat.py`、`SpringHatGeometry.java` **三处**，必须一起改；改完重跑生成脚本。头顶落点还联动 `SpringHatRenderer` 的 `HEAD_POSE_SCALE`（0.1 = 1/16 × 1/0.625）与 `HEAD_POSE_DROP`（0.4 = 0.25/0.625）两个常量，以及 `display.head` 的 `rotation/scale/translation` —— 两边是同一套推导，改一边必须改另一边（见 7.4）。 |
| 弹簧贴图花掉/色板被平铺成小方块 | 实时几何的顶点 UV 忘了乘 `SpringHatGeometry.PIXEL`（1/16）。`entityCutoutNoCull` 直接绑定贴图，UV 必须是 0..1，写 0..16 的像素值会被平铺 4×4 遍。 |
| 模型不动 / 拖尾没有 / 爆炸还是原版粒子 | 分别对应：没注册动画（或 `slots` 排除了该上下文、振幅全为 0）、没注册拖尾、没注册撞击处理器（或该堆叠没有皮肤组件）。见依赖模组 `docs/skin-effects-api.md` 第 3 节。 |
| 只有普通手雷有黑洞外观，粘性雷没有 | **这是刻意的设计**：`restrictToItems` 把皮肤限制在普通手雷上。想让三种手雷通用，删掉 `BlackHoleGrenadeSkin#restrictToPlainGrenade()` 里的调用即可。 |
| 整合包里报 `Skin API registrar failed for mod xxx` | 你的 `registerSkins()` 抛异常了。依赖模组会**回滚这个扩展本次的注册（含特效）**并继续加载其它扩展；日志里有「rolled back N partial registration(s)」与回滚的特效条数。修好后 `/hlt skins reregister` 重试。 |
| 日志出现 `Skin provider xxx targets skin API vN but this build provides v3` | `fabric.mod.json` 的 `custom."habitrain_lottery:skin_api".version` 必须写成 `3`，并使用 `habitrain_lottery` ≥ `1.1.27`。 |
| 日志出现 `targets skin effects API vN but this build provides vM` | `custom."habitrain_lottery:skin_effects".version` 写错。改成 `1`。 |

---

## 11. 相关文档

- 皮肤 API 参考（依赖模组仓库内）：
  - `哈比列车抽奖补齐/docs/skin-api.md`（皮肤 API v3 语义：注册、模型与贴图约定、语言键）
  - `哈比列车抽奖补齐/docs/skin-effects-api.md`（皮肤特效 API v1：动效 / 拖尾 / 命中特效 / 物品限制）
- API 源码（权威定义）：`哈比列车抽奖补齐/src/main/java/com/habitrain/lottery/api/skin/`
  - `HabiSkinApi.java`、`SkinDefinition.java`、`SkinItems.java`、`SkinRegistrar.java`
  - `SkinEffects.java`、`SkinAnimation.java`、`SkinImpactContext.java`、`SkinImpactHandler.java`、`SkinTrailHandler.java`
- 客户端模型解析与动效包装：`哈比列车抽奖补齐/src/main/java/com/habitrain/lottery/client/SkinClient.java`
  与 `SkinAnimationModels.java`、`mixin/client/IndependentSkinRendererMixin.java`
- 特效接线：`哈比列车抽奖补齐/src/main/java/com/habitrain/lottery/bridge/SkinEffectRuntime.java`、
  `mixin/GrenadeImpactEffectMixin.java`、`client/SkinTrailTicker.java`
- 皮肤目录加载：`哈比列车抽奖补齐/src/main/java/com/habitrain/lottery/skin/SkinContentBootstrap.java`
- 本包关键实现：
  - 物理：`src/main/java/com/mike/habitrainskins/client/spring/SpringHatPhysics.java`
  - 几何与实时渲染：`client/spring/SpringHatGeometry.java`、`client/spring/SpringHatRenderer.java`
  - 头顶接管：`src/main/java/com/mike/habitrainskins/mixin/client/CustomHeadLayerMixin.java`
  - 底物与皮肤声明：`item/SpringHatItem.java`、`HabitrainSkinsItems.java`、`SpringHatSkin.java`、
    `BlackHoleGrenadeSkin.java`
  - 美术与预览：`tools/generate_black_hole_assets.py`、`tools/generate_spring_hat_assets.py`、
    `tools/preview_black_hole_model.py`、`tools/preview_spring_hat.py`
- 原版依据（本包核对过的字节码/资源，改动时务必复查）：
  - `net/minecraft/client/renderer/entity/layers/CustomHeadLayer#render`：头顶槽位的三分支
    （`BlockItem` 头颅 / `ArmorItem`+HEAD 跳过 / 其余走 `ItemDisplayContext.HEAD`）；
  - `net/minecraft/client/model/HumanoidModel#createMesh`：头部立方体为 `addBox(-4,-8,-4,8,8,8)`，
    即“枢轴在脖子、头顶在 y=-8（模型空间 +Y 朝下）”；
  - `assets/minecraft/models/item/generated.json`：`display.head` 的默认值
    `rotation [0,180,0] / translation [0,13,7]`（**不是**给“戴在头上”调的，帽类皮肤必须自己写）。


## 路障帽资源维护（1.0.16）

`hat/traffic_cone` 使用原版方盒模型组成 12 层四棱锥，底座宽 10、锥体底宽 8.5、
总高 13 模型单位；底面位于头部枢轴上方 8 单位。32×32 图集使用清晰的像素色块，
白色警示带的侧面和台阶顶面使用同一材质。共 14 个元素、71 个面，取消了锥体内部不可见的底面。
衣柜图标采用斜视角展示厚度；头顶保持刚性跟随。

```bash
python tools/generate_traffic_cone_assets.py
python tools/preview_traffic_cone.py
./gradlew build --no-daemon
```

预览输出为 `build/preview/traffic_cone.png`，从左到右为物品、正面、侧面、四分之三佩戴。
四个视角均读取实际发货 JSON 和 PNG，佩戴视图使用 `display.head` 推导落点；这是离线预览，
不代替游戏内衣柜、第三人称、隐身和多人同步验收。


## 9. 苍星织梦魔法棒刀皮（knife/astral_wand，1.0.17）

- **模型**：深蓝缠柄、银月笼架、悬浮冰蓝晶核、银金双层星轨，127 个立体构件；64×64 像素图集。
- **动作（1.0.49）**：关键帧时间轴，第一/第三人称双轨同一时间，打断时从当前姿态过渡。拔杖约 0.8 秒（后撤、上甩翻转、冲过头回稳）；蓄力 6 tick（下沉聚气→高举压到脑后，空手前伸瞄准、肩背后拧，持续蓄力时轻颤）；松手约 2 tick 砸至冲击点，急停回弹，躯干前倾回拧、空手后摆，第一人称镜头下震，约 0.75 秒回到护势；普通挥手为独立横扫；击杀在收势后转杖高举。晶核与双星轨仍逐 tick 积分转速，爆晶在冲击帧触发；短按只下沉并带小火花。所有手持特效在模型局部坐标中绘制。
- **击杀**：只有服务端确认 `knife_stab` 且凶手主手实际带本皮肤时触发；星环扩散、晶核闪耀、紫水晶音效，然后约 1.9 秒复位。护盾挡刀不会触发成功击杀演出。
- **兼容**：不改攻击范围、蓄力阈值、伤害、冷却或击杀收益。第一、第三人称与左右手共用 Player Animator 动作；副手已持有物品时保留其动作。换世界/断线清理状态。

资源再生成：`python tools/generate_astral_wand_assets.py`（Python + Pillow）。

验证：`./gradlew build --no-daemon` 检查资源，覆盖拿起渐入、SPEAR 抬臂、手腕补偿后的晶核朝向、第一人称可见范围、左右镜像、俯仰/转头矩阵、实际模型握点、8 tick 内明显加速、跨 tick 相位连续性、实际水晶聚能落点、蓝红材质比例、有界爆晶、短按取消、松开与命中挥手去重、攻击/击杀末帧连续收势。
`./gradlew -I tools/client-smoke.gradle -PwandSmoke runClient --no-daemon` 使用工作区整合包依赖，检查击杀/渲染 mixin、四个烘焙部件；自动创建一次性平坦测试世界，检查真实玩家的左右手、第一/第三人称持握、蓄力/挥击、占用副手、普通挥手与收势。截图输出到 `build/client-smoke-run/screenshots/wand-*.png`，成功日志为 `ASTRAL_MELEE_WORLD_OK`。这是本地客户端冒烟检查，不代替多人对局验收。

多人验收：两端安装同一版本，在衣柜装备后由另一名玩家观察持握、举刀、取消举刀与成功刀杀；再核对护盾挡刀与普通刀/枪杀效果。


## 10. 法式硬通货（bat/baguette）

管理员发放：`/hlt skins unlock @s bat baguette`，随后在 `/hlt skins` 的球棒分区装备。
适用现有球棒底物，不添加额外武器；管理员解锁后可在衣柜装备。

- 完整 → 磕角 → 侧面掉皮 → 尖端破裂 → 撕裂断口 → 大块缺损。每次服务端确认的玩家棒击推进一层，
  五次后停在末层，后续命中继续迸出碎屑；空挥、打方块、远程伤害不推进。
- 哈比列车的自定义棒击和原版玩家近战都接入，护盾接触可掉屑，同一 tick 去重。
- 外观状态保存在这根球棒的 `minecraft:custom_data` 中，保留其他模组数据，并由原版同步/存档；
  换手、丢出拾取、重登不重置，新的球棒从完整状态开始。其他皮肤不读取这个字段。
- 第一/第三人称、左右手使用真实模型姿态发射碎屑；隐身、旁观、背包与衣柜预览不产生落屑。
- 手持每只手每 12 tick 最多 1 片，24 格外停发；命中每次请求 10 片，32 格外不创建。
  客户端共享硬上限为全部/减少/最少粒子设置下的 160/80/32 片，每 tick 最多 16/8/3 片。
- 碎屑受重力和原版方块碰撞影响（含半砖、楼梯），落地平放约 2.5 秒并淡出，最长 6 秒；
  不生成掉落物或服务端实体，切换世界、重载资源和断开连接清空。
- 128×64 共用贴图；六套闭合表面由 `tools/generate_baguette_assets.py` 同源生成，
  每套只有 149–186 个合并外露面，无内部面。

构建测试覆盖 100 次连续破损不改变物品功能、异常存档阶段钳制、六阶段实心体积/握持一致性，
以及 200 个并发生成源连续一分钟的粒子预算。
`./gradlew -I tools/verify-release-mixins.gradle build --no-daemon` 同时检查发行版棒击注入的方法映射。
客户端烟测：`./gradlew -I tools/client-smoke.gradle runClient --no-daemon`，自动保存六阶段模型截图，
在 `build/client-smoke-run` 中创建一次性平坦测试世界，检查完整方块、下半砖、楼梯落地、
第一/第三人称手持发射和碎屑到期清理，然后截图并退出。
烟测使用移除可选语音插件入口的 core 测试副本，以隔离其提前解析 SPI 的初始化顺序问题；
原始前置 jar 和交付皮肤 jar 均不包含这项测试环境调整。


## 翠影爪刃（knife/emerald_claw，1.0.35）

沿用原本测量的弯钩轮廓、三处指槽和尾环，改用半单位台阶刃与握柄、四分之一单位的空心方块尾环。
薄荷色刃口、翠绿刀身、深灰握柄和金属护手由 32×32 像素画放大成 256×256 图集，保留硬边、不做平滑插值。
Fabric 在资源重载时一次性烘焙网格，衣柜、背包、掉落物和双视角手持使用同一套几何；
模型 JSON 也由同一批方块生成，资源包移除网格时仍可回退。

第一人称刀手从屏幕右下沿斜向进入画面，空手从左下沿配合；攻击允许持刀手臂大幅抬至右上沿。
视角向下时两臂随俯仰调整，让它们靠近可见的躯干。FirstPerson Model 的重复手臂仍由兼容层隐藏。
第一人称双手的整体朝向固定跟随视线，左右横移时不会被身体转向带偏；第三人称保留身体转向。
持续满蓄力时只做轻微上下抖动，约每半秒一周期，幅度固定，手臂角度和刀刃旋转保持稳定。
本地长按会跨过上游刀每 110 tick 自动结束并重新使用的间隙，松键时才播放蓄力攻击动画。
切刀约 1.35 秒：抬手、绕尾环快速翻刀、
接回低位反握。攻击在约 0.235 秒到达右上挑切最高点，高位保持至约 0.5 秒，再沿独立弧线回收；
约 1.2 秒后开始换握和绕环，约 2 秒进入掌前检视并稳定展示约 4.2 秒，最后回到反握。转环期间尾环固定在掌心。
检视可被再次攻击或蓄力平滑打断；松手后的短期挥手回声去重。左右手镜像、逐帧插值，
仍由上游决定攻击阈值、伤害和冷却。游戏中关闭 FirstPerson Model 后立即恢复普通第一人称渲染。

普通玩家近战的致命/非致命伤，以及服务端确认的 SRE `knife_stab` 击杀，都会在受击表面
瞬间迸出绿色亮芯、薄荷粉尘和定向自发光碎晶。同一受击者同 tick 去重；格挡、无伤害、
手持刀时产生的远程伤害不触发。粒子逐帧缩小淡出，不生成实体或掉落物。

解锁：`/hlt skins unlock @s knife emerald_claw`，在 `/hlt skins` 刀分区装备。

维护与验证：

```bash
python tools/generate_emerald_claw_assets.py
./gradlew build --no-daemon
python tools/preview_emerald_claw.py
./gradlew -I tools/client-smoke.gradle -PclawSmoke runClient --no-daemon
python tools/preview_claw_first_person.py
./gradlew -I tools/client-smoke.gradle -PclawSmoke -PclawQuick -PwithFirstPerson runClient --no-daemon
./gradlew -I tools/client-smoke.gradle -PclawSmoke -PclawStability runClient --no-daemon
```

生成器：`tools/claw_mesh.py` 的原轮廓量化方块与 `tools/generate_emerald_claw_assets.py` 的像素图集。
预览直接读取发行网格和贴图，动作预览使用 JUnit 导出的实际 Java 变换矩阵，文件输出到 `临时/`。
单元测试检查像素台阶、网格与回退模型一致、UV、环孔、左右手持握、转环固定点、动作连续性和收势。
客户端烟测创建临时平坦世界，截取双手/双视角、蓄力、上挑切、换握、转环、四秒检视与收势，并检查检视中再次攻击及真实普通近战
致命/非致命伤的粒子事件及间接伤害排除。截图在 `build/client-smoke-run/screenshots/claw-*.png`。
多人 SRE 对局仍需在客户端与服务器安装同一版本后验收。


## MCS2 阵营匕首刀皮

`knife/t_knife`（C / 原包 T 阵营）与 `knife/ct_knife`（CT 阵营）均为蓝色品质。
使用 Mike 提供的 MCS2 Gunpack 1.0.4 hotfix3 中的原始模型与贴图，
第一人称手部随原包拔刀、攻击和检视轨道运动，支持左右惯用手和真实玩家皮肤。

装备刀皮时播放拔刀；每次现有刀具挥击后依次播放 **攻击 → 检视 → 待机**。
再次挥击立即中断检视，使用 0.12 秒过渡衔接下一次攻击。动画按游戏 tick 推进，
暂停时停止；切换皮肤、槽位或惯用手后重新拔刀。副手持物时保留其正常显示。
背包、衣柜、第三人称与掉落物使用完整的图集模型。

第三人称使用独立的玩家动作层：C 刀低位护势、CT 刀稍高的预备持刀，拔刀后自然进入护势；
普通攻击带斜切、躯干转动与空手配重，右键蓄力抬到肩侧并反握，松手向前挥刺后收回。
检视在身前缓慢翻看刀刃和刀背。手腕转刀围绕刀柄握点进行，不会让刀柄离开手掌。
与第一人称共用 tick 时间线和打断过渡，连击、检视中蓄力及提前松手都从当前动作衔接。
行走保留小幅持刀摆臂，左右惯用手完整镜像，保留蹲姿的肩部高度；
副手持物不参与配重，副手使用物品、睡眠、游泳与鞘翅飞行保留原有姿态。

`1.0.62` 起，C / T 刀和 CT 刀均支持 **右键抬刀反握蓄力 → 保持预备姿势 → 松手挥刺 → 检视收尾 → 待机**。
蓄力姿势来自各自原包 `melee_push` 的反握预备帧，平滑抬到肩侧，蓄满后保持姿势并渐渐出现细微颤动。
松手沿原包肘部、手腕和刀身的挥刺轨迹出刀，随后平滑收回并衔接检视。
适配时跳过原包的单帧拉到镜头后的起手及隐藏刀身的收势帧；整个蓄力和释放过程刀柄贴合真实玩家手掌。
蓄力时长读取上游蓄力 API，
通常为 8 刻，2D 视角效果下为 4 刻；和上游一样，需超过阈值才播放释放攻击。
提前松手平滑回到待机；刺空也会播放完整动作。随后到达的服务端挥手不会重复启动攻击，
再次蓄力可以立即中断检视或上一次释放。此行为用于两把刀的第一人称动画。

导入工具只复制资源和数值动画，不执行原包脚本，也不读取或修改刀具伤害、冷却与耐久。

```bash
python tools/import_mcs2_knives.py
./gradlew build --no-daemon
# 游戏内模型、攻击接检视、连续攻击打断及左右手检查（测试世界）
./gradlew -I tools/knife-smoke.gradle runClient --no-daemon
# 两把刀的第三人称拔刀、攻击、蓄力、检视、左右手、副手、蹲姿和跑动验收
./gradlew -I tools/knife-smoke.gradle -PknifeThirdPersonSmoke runClient --no-daemon
```
