# 1.0.45：导入七个白色品质皮肤

本次只导入 `临时/` 顶层的七个 `.bbmodel` 皮肤源文件。原文件保留，开发副本位于
`tools/blockbench-skins/models/`；JAR 和 `test/` 不属于皮肤资源。

| 皮肤 | 分类 | 品质 |
| --- | --- | --- |
| astro_grenade | grenade | WHITE |
| dark_spear | knife | WHITE |
| lava_blade | knife | WHITE |
| plasma_lance_gun | revolver | WHITE |
| sci_fi_pistol | revolver | WHITE |
| scimitar | knife | WHITE |
| tech_core | grenade | WHITE |

分类暂按默认选择使用；原有七款皮肤的品质保留。

转换保留全部 1215 个立方体、原始面 UV 与合法的单轴旋转。几何按同一比例缩放到物品
模型范围，持握变换恢复各武器的显示尺寸。七张 PNG 与源文件的内嵌图片逐一 SHA-256
比对，全部相同。每款都有基础模型和 `_in_hand` 模型，补齐中英文名称和描述。
科技核心的 GUI 和持握朝向经过调整，使正面核心可见。

验证结果：

- `./gradlew build` 成功；72 项现有 JUnit 测试通过，无失败或错误。
- 构建资源自检通过：坐标、UV、离散旋转、PNG 引用、新增皮肤资源成套性和语言键。
- `./gradlew -I tools/client-smoke.gradle -PimportedSmoke runClient` 成功，客户端为
  Minecraft 1.21.1 / Fabric Loader 0.18.2，配合抽奖补齐 1.1.43。
- 实际目录中七个新增条目均为 `WHITE`，主题色使用白色品质色；本模组统计为十四款皮肤。
- 十四个基础/手持模型均成功烘焙且含有面；通过实际物品渲染管线截取 GUI、第三人称左右手、
  第一人称左右手与掉落六种显示上下文。该测试检查显示上下文，不是多人对局动作验收。
- 发布 JAR 包含全部 21 个新增模型/贴图资源及注册类；不包含开发用 `.bbmodel` 或冒烟测试类。

截图：`build/client-smoke-run/screenshots/imported-skins-*.png`。
发布包：`../临时/habitrain_skins-1.0.45.jar`。

七款目前使用底物原有的动作，没有新增自定义攻击、换弹或命中特效。
