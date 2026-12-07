# 皮肤包 1.0.44：上游外观与帽子可见性修复

日期：2026-09-28。对应 [原审核报告](../../哈比列车抽奖补齐/docs/review-skin-api-upstream-2026-09-28.md) 的 F-01 至 F-04。

## 修复结果

| 问题 | 修复后的行为 |
| --- | --- |
| F-01：jeb 等外观替换仍显示本人的帽子 | 虚拟帽子、真实头部底物和弹簧物理共用 `HatAppearanceResolver`。通过上游 `HatEquipmentApi.resolveDisplayedOwnerUuid` 解析显示外观的拥有者，再读取独立帽子缓存；目标没有帽子时隐藏，不回退本人的帽子。 |
| F-01：固定伪装仍暴露帽子 | `DISGUISE` 和上游固定外观隐藏判定同时生效。通过 Mixin Invoker 复用上游固定外观条件，避免另外维护角色列表。 |
| F-02：忽略观察者专属隐身 | 使用当前观察者的 `isInvisibleTo` 最终结果。阿蒙附身目标等仅对某一观察者隐藏的状态，也隐藏帽子；允许看见隐身身体的观察者看到 15% 透明度的帽子。 |
| F-03：真实帽子隐身后回退静态模型 | 应隐藏时吞掉目标头部物品渲染调用，保留外层姿态栈配对。动态弹簧帽返回“已处理”，不会继续绘制静态帽子；路障使用相同可见性。 |
| F-04：帽子显示设置与衣柜预览失效 | `hideAllHats` / `showOwnHatOnly` 对虚拟帽子和真实帽子均生效。衣柜不叠加已装备虚拟帽子，仍能显示当前选中的真实预览底物。 |

第三人称帽子保留玩家原有缩放矩阵；透明静态物品使用透明图集管线，动态弹簧使用透明独立贴图管线，两者都衰减顶点 alpha。非帽子头部物品沿用原路径。

实际客户端验证还发现弹簧帽静态 JSON 元素使用了非法的 ±15° 旋转，导致模型无法加载。模型和生成脚本现在将这些角度量化为 ±22.5°，保留分段数量和贴图；构建检查只允许原版支持的 -45°、-22.5°、0°、22.5°、45°。新增原版 `BlockModel` 解析回归测试，避免只验证 JSON 语法而漏掉模型规则。

外部 API 注册、抽奖补齐 Mod Menu 统一入口、衣柜目录和仓库资产链路在原审核中已确认支持，本次修复位于皮肤包；抽奖补齐的现有界面改动保留。

## 验证

使用 Minecraft / Fabric 1.21.1，上游 4.3.0、core 2.0.21、抽奖补齐 1.1.43 与皮肤包 1.0.44。顺序运行 Gradle，测试世界位于皮肤包 `build/client-smoke-run/saves/`。

- 72 项自动测试：0 失败、0 错误、0 跳过；包括观察者决策、透明顶点管线与原版静态模型解析。
- 44 项真实客户端检查：使用真实上游 Mixin、玩家渲染器、模型烘焙和帽子同步包，在测试客户端创建 RemotePlayer 作为被观察对象。
- 客户端检查覆盖：jeb 拥有者切换与未知拥有者、虚拟与真实帽子、隐藏全部 / 仅自己、DISGUISE、疯魔固定外观、阿蒙观察者隐藏、普通隐身不可见 / 创造 OP 可见、透明度 38/255、衣柜预览去重，以及 0.4 / 1 / 2 倍身体缩放。缩放检查比较实际输出几何高度，而非仅检查是否有顶点。
- 弹簧帽和路障的衣柜模型可用，静态背包模型有烘焙几何。
- 原有印花集、苍星织梦、法式硬通货和翠影爪刃客户端启动检查通过。
- 10 项发布 Mixin / 上游签名检查及皮肤资源自检通过，正式 `build` 成功。

运行命令：

```powershell
$env:GRADLE_USER_HOME='D:\Backup\mc mod\.gradle-user-home'

# 皮肤mod：正式构建、测试与发布环境签名检查
.\gradlew.bat -I tools\verify-release-mixins.gradle build --offline --gradle-user-home 'D:\Backup\mc mod\.gradle-user-home' --console=plain

# 皮肤mod：当前抽奖补齐版本的客户端验证
.\gradlew.bat -I tools\client-smoke.gradle runClient -PhatSmoke --offline --gradle-user-home 'D:\Backup\mc mod\.gradle-user-home' --console=plain
```

客户端输出标记：`HAT_COMPATIBILITY_OK: 44 actual client checks`。截图见 [九种显示状态对照](../build/client-smoke-run/screenshots/hat-compatibility.png)。构建日志在 `build/hat-release-build.log`，客户端日志在 `build/hat-smoke-gradle.log` 和 `build/client-smoke-run/logs/latest.log`。测试装置不会进入发布 JAR。

## 交付与范围

发布包已复制到 `D:\Backup\mc mod\临时\habitrain_skins-1.0.44.jar`，与 `build/libs` 包的 SHA-256 一致：

`1AB182A15658B058D1973DB10E4DFF4A51FBBC1FCBA2A4C3D24C5ECF7AC284F2`

jeb、阿蒙可见性与固定外观条件有上述实际客户端检查。双重人格、变形者、嬉命人、窃皮者和阿蒙夺舍的帽子跟随复用上游同一拥有者解析链；本次没有逐职业完成多人完整对局回归，也没有将测试结论扩展到其他上游版本。
