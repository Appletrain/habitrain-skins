# 皮肤开发工作台

工作台使用本项目的 Minecraft 1.21.1 / Fabric 开发客户端、真实资源重载、皮肤渲染器和动画状态机。启动一次后，可以持续修改模型、贴图和资源动画并预览，不用为每次资源修改重新启动整合包。

## 启动

在 `/home/Mike/mc mod/皮肤mod` 的终端中运行：

```bash
./gradlew -I tools/workbench.gradle runClient --no-daemon --offline
```

默认使用已有缓存离线启动，自动进入工作台。需要 Java 21，以及本仓库中已经配置的前置模组和 Gradle 依赖；首次补齐依赖时去掉 `--offline`，之后继续使用默认离线启动。

```bash
# 在线补齐依赖启动
./gradlew -I tools/workbench.gradle runClient --no-daemon
# 同时检查 FirstPerson Model 兼容环境（需指定工作区内的 Fabric 1.21.1 FirstPerson JAR）
./gradlew -I tools/workbench.gradle runClient --no-daemon --offline -PwithFirstPerson -PfirstPersonJar='./libs/firstperson-fabric-2.7.1-mc1.21.1.jar'
# 自动验证、截图、导出，然后关闭客户端
./gradlew -I tools/workbench.gradle runClient --no-daemon --offline -PworkbenchSmoke
```

启动命令使用项目 wrapper，并添加 `--no-daemon`；关闭工作台后等待本次 Gradle 和 Java 子进程退出。客户端数据、配置和本地场景保存在 `build/workbench-run/`，不会使用日常客户端的存档。

## 日常操作

左侧搜索并选择皮肤，右侧切换视图和编辑资源，中央拖动旋转、滚轮缩放，下方拖动时间轴。

| 操作 | 用途 |
| --- | --- |
| 模型视图 | 独立观察模型、贴图及骨骼动作 |
| 人物视图 | 真实玩家模型上的持握、帽子和背饰；首次使用自动创建本地场景 |
| 第一人称 / 世界第三人称 | 真实游戏渲染管线中的持握和视角效果 |
| 左右手 / 副手切换 | 检查镜像与副手占用 |
| 输入序列 | 待机、拔出、攻击、蓄力释放、短按取消、连续打断、检视、换弹、击杀收势 |
| 单段动画 | USP-S、沙漠之鹰、CT/T 刀的原始 geometry 动画轨道 |
| 速度 / 循环 / 时长 | 慢放、单次播放、调整导出区间 |
| 背景 / 光照 | 模型视图中的三种背景和光照 |
| 保存会话 | 记住皮肤、视图、相机和播放设置 |

输入序列会重放已有状态机的使用、挥击和打断历史。不同皮肤支持的动作不同：例如换弹用于枪械，击杀收势用于苍星织梦；静态皮肤保持其原本行为。

| 快捷键 | 操作 |
| --- | --- |
| Space | 播放 / 暂停 |
| ← / → | 前后移动 1 tick（0.05 秒） |
| PageUp / PageDown | 前后切换皮肤 |
| F2 | 保存当前预览截图 |
| F6 | 强制资源重载 |
| E | 在本地场景中触发视觉粒子；首次会先进入场景 |
| Esc | 关闭面板，进入本地世界自由操作；导出时取消导出 |
| F8 | 从本地世界重新打开工作台 |

输入框获得焦点时，快捷键让位给文字编辑。世界视图的光照来自真实世界。E 使用黑洞核心、翠影碎晶或通用提示粒子；粒子的物理运动继续按游戏 tick 推进，时间轴主要控制骨骼与模型动画。

## 编辑和热重载

自动重载默认开启，每秒检查一次 `src/main/resources/assets/`。外部编辑器保存 JSON 或 PNG 后，工作台先检查修改，再同步到开发客户端的资源目录并重载。支持修改和删除资源；文件尚未保存完整或验证失败时，界面显示错误，并保留上一批可用输出。JSON 编辑保存前也会验证。

右侧“资源 ◀ / ▶”在当前皮肤的 geometry、模型、手持模型和 motion 文件之间切换。“筛选字段”按 JSON 路径过滤，选择字段后输入 JSON 值，例如 `15`、`0.25` 或 `"inspect"`，再点“保存”。这会修改项目源文件，重新打开项目和正式构建都会保留修改。

每次面板保存前的原文件放入 `build/workbench-history/`；“撤销”按本次会话的编辑顺序恢复源文件并重载。外部编辑器的保存不进入面板撤销栈。添加骨骼、关键帧、贴图和新皮肤等结构修改，可以继续使用现有资源编辑器或生成脚本，工作台会观察保存后的资源。

## 翠影爪刃和苍星织梦的资源动作

两款原先写在 Java 中的动作现在支持可热重载的 JSON 覆盖：

- `src/main/resources/assets/habitrain_skins/motion/emerald_claw.json`
- `src/main/resources/assets/habitrain_skins/motion/astral_wand.json`

初始 `tracks` 为空，保持现有正式动作。选择这两款皮肤后点“生成可编辑动作”，会导出当前 Java 动作的原始关键帧；已有非空轨道时拒绝覆盖。随后切换到 motion 资源，筛选轨道或通道字段，修改数值、保存并预览。导出后，正式皮肤 JAR 同样读取这些资源。

格式示意（`values` 必须包含该皮肤的全部通道，此处为说明而省略）：

```json
{
  "format": 1,
  "channels": ["通道说明，顺序固定"],
  "tracks": {
    "draw": [
      {"tick": 0, "values": [0, 0]},
      {"tick": 10, "values": [1, 1]}
    ]
  }
}
```

`tick` 单位是游戏刻（20 tick = 1 秒），同一轨道必须严格递增。通道间使用单调三次插值。删除某条轨道会恢复该动作的 Java 默认值。

爪刃的 `draw` / `attack` / `idle` 各有 18 个通道，顺序见文件的 `channels`：双臂位置为模型像素、双臂和躯干角度为弧度、手腕角度为度。可另外添加 `charge` 轨道，时间为蓄力进度乘以生产状态机的蓄力刻数。

苍星织梦每条轨道有 15 个通道。`draw`、`charge`、`smash`、`sweep`、`flourish` 分别有 `_first` 和 `_third` 两种视角。手臂、躯干角度为弧度，手腕和相机角度为度，肩部位置为模型像素；`support.weight` 是权重。呼吸、过渡、转环等生产逻辑仍由原有状态机组合。

USP-S、沙漠之鹰和 CT/T 刀继续在 `geometry/<id>.json` 的 `animations` 中编辑原始轨道。其轨道时间使用秒，不能与上述 motion 的 tick 混用。

## 导出和验证

“截图”导出中央预览区域的 PNG，以及包含皮肤、视图、动作、时间、相机设置和资源 SHA-256 的 JSON。界面控件不进入截图。

世界视图把完整游戏画面按原始宽高比缩放到中央预览区，左右手画面不会被侧栏遮住；上下留白也会进入导出。JSON 的资源摘要记录对应项目源文件。

“序列”从 0 到当前时长按 20 fps 导出 PNG；每帧先定位动画再等待渲染，并写入 `manifest.json`。“全皮肤”导出全部已注册皮肤的模型预览。取消会保留已完成的帧，并在清单中标记 `complete: false`。

输出位置：

- `build/workbench-exports/shots/`：单张截图与参数。
- `build/workbench-exports/sequence-*/`：动作帧序列与清单。
- `build/workbench-exports/catalog-*/`：全皮肤截图与清单。
- `build/workbench-session.json`：会话设置。
- `build/workbench-verification/`：自动验证中的完整界面截图。
- `build/workbench-client-result.txt`：自动客户端验证结果；成功必须包含 `WORKBENCH_CLIENT_OK`。

开发工作台和生产模组一起构建测试：

```bash
./gradlew -I tools/workbench.gradle test build --no-daemon --offline
```

工作台类、界面和调试 Mixin 只加入开发启动，不进入发布 JAR。资源动作加载器进入正式皮肤模组。发布构建会按项目规则将皮肤 JAR 复制到 `/home/Mike/mc mod/临时`。

Java 逻辑、注册和 Mixin 的修改仍需重新编译并重启这个开发客户端。服务器伤害、多人同步和整合包兼容性仍应在完整环境验收；工作台直接验证当前皮肤的模型、动作和客户端显示。
