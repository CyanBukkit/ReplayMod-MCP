# ReplayMod MCP 插件

这是一个客户端插件：在 ReplayMod 回放打开时启动本机 MCP 服务，让能看图的文本模型观察全视角画面，决定关键帧时间、坐标和相机角度，再写回 ReplayMod 相机路径。

本仓库不包含 ReplayMod 本体。请先安装对应版本的 ReplayMod，再把**同一个**插件 jar 放进该实例的 `mods`。

交付方式与 [SharedShaderPacks](https://github.com/CyanBukkit/SharedShaderPacks) 相同：一个通用 jar，由加载器识别自己的元数据，再启动对应入口。插件不包含 SharedShaderPacks 的光影功能。

## 工作流

1. 打开 ReplayMod 回放。
2. 插件在 `http://127.0.0.1:18765/mcp` 提供 MCP。
3. 模型调用 `capture_all_directions`，得到一张带标签的全视角压缩图。
4. 模型根据图像决定 `time_ms`、`x/y/z`、`yaw/pitch/roll`。需要变速或停留时，再决定对应的 `timestamp_ms`。
5. 模型用 `apply_camera_path` 同时写回位置关键帧和时间关键帧。
6. 模型调用一次 `preview_keyframes`，用一张故事板图核对整条路径。
7. 需要时用 `play_path` 播放。用户要求导出时，用 `start_render` 开始渲染，并轮询 `render_status` 直到完成，再报告输出路径。

Codex、Claude、豆包共用同一份 Skill：

- `skills/replaymod-camera/SKILL.md`

其他能看图的文本模型也可以直接调用同一组 MCP 工具。不需要 API key。

## 安装

把这一个 jar 放进 `mods`，和对应版本的 ReplayMod 放在一起：

```
dist/replaymod-mcp.jar
```

1. 按 ReplayMod 官方要求安装加载器：1.12.2 及以下用 Forge，1.14 及以上用 Fabric。
2. 把对应 ReplayMod jar 放进 `mods`。
3. 把 `replaymod-mcp.jar` 也放进同一个 `mods`。不用按 Minecraft 版本或加载器再挑插件 jar。
4. 启动游戏并打开一个回放。日志里应出现 `[ReplayMod MCP] listening on http://127.0.0.1:18765/mcp`。

不要把 stdio 代理 jar 放进 `mods`。`replaymod-mcp-stdio.jar` 只在 MCP 客户端只支持 stdio 时，于游戏启动后在本机运行。

这个 jar 里同时有各加载器的入口，但每个加载器只实例化自己的那一个：

- Fabric 读 `fabric.mod.json`，只构造 `ReplayModMcpFabric`
- Forge 1.13.2 读 `META-INF/mods.toml`，只构造带 `value` 的 `net.minecraftforge` `@Mod` 的类
- Forge 1.8–1.12.2 读 `mcmod.info`，用同一个 Forge 类上的 `modid`。这个类的构造函数发现还是旧加载器时什么都不做，真正的初始化在 `@Mod.EventHandler`
- Forge 1.7.10 读 `mcmod.info`，构造带 `cpw.mods.fml.common.Mod` 的 `ReplayModMcpForge1710`。1.8 及以后的 Forge 不使用这个注解

游戏版本会自动读：Fabric 的 `getRawGameVersion`、minecraft 模组版本、Forge 的版本信息、客户端 jar 里的 `version.json`。实例目录名以版本开头时（例如 `1.21.11-Fabric_0.19.3`）只在上面都失败时才用。也可用 `-Dreplaymodmcp.mcversion=1.12.2` 覆盖。

Fabric 版本建议同时安装 Fabric API，以便插件注册客户端 tick / 渲染回调。没有 Fabric API 时，插件仍会尝试通过 Minecraft 客户端任务队列工作。

可用 `-Dreplaymodmcp.port=18765` 或环境变量 `REPLAYMOD_MCP_PORT` 改端口。

## 连接 MCP

Streamable HTTP / JSON-RPC：

```text
POST http://127.0.0.1:18765/mcp
```

也提供旧式 SSE：

```text
GET  http://127.0.0.1:18765/sse
POST http://127.0.0.1:18765/message?sessionId=...
```

如果客户端只支持 stdio，先启动游戏，再运行：

```bash
java -jar dist/replaymod-mcp-stdio.jar
```

stdio 代理默认转发到 `http://127.0.0.1:18765/mcp`，可用第一个参数或 `REPLAYMOD_MCP_URL` 覆盖。

健康检查：`GET http://127.0.0.1:18765/health`

## 加载 Skill

Codex、Claude、豆包都加载同一个目录 `skills/replaymod-camera`：

- Codex：把 `skills/replaymod-camera` 放到 Codex 的 skills 目录。
- Claude：把 `skills/replaymod-camera` 放到 Claude 的 skills 目录。
- 豆包：把 `skills/replaymod-camera` 作为技能/提示词目录加载。

这份 Skill 要求只通过 MCP 工具观察、跳转、移动相机、写关键帧、播放和渲染。不要用 Shell 或本地游戏文件代替这些工具，也不要点击或自动化 Minecraft 窗口。看过合成图并决定关键帧后，必须同时写入位置关键帧和时间关键帧，然后只调用一次 `preview_keyframes` 核对整条路径。如果跳转失败，或 `current_time_ms` 没有到达请求时间，停止并报告，不要继续预览。

## MCP 工具

| 工具 | 作用 |
|---|---|
| `replay_status` | 回放是否打开、当前时间、时长、相机姿态、版本和 MCP 地址 |
| `capture_all_directions` | 拍摄当前视角和六个方向，合成一张带标签的图，保存 PNG，并以 MCP image 返回 |
| `seek_timeline` | 跳到指定 `time_ms`。成功后返回的 `current_time_ms` 应到达该时间；否则返回错误 |
| `set_camera` | 移动相机，不写关键帧；可选先跳时间。带 `time_ms` 时同样检查跳转结果 |
| `list_keyframes` | 列出 ReplayMod 相机路径关键帧 |
| `add_keyframe` | 新增位置关键帧 |
| `update_keyframe` | 更新已有位置关键帧 |
| `remove_keyframe` | 删除指定时间的位置关键帧 |
| `apply_camera_path` | 用一组位置关键帧替换当前相机路径，并默认同时写入匹配的时间关键帧 |
| `list_time_keyframes` | 列出时间关键帧。`time_ms` 是路径时间轴位置，`timestamp_ms` 是录像时间戳 |
| `add_time_keyframe` | 新增时间关键帧，参数为 `time_ms` 和 `timestamp_ms` |
| `update_time_keyframe` | 更新指定 `time_ms` 的录像时间戳 |
| `remove_time_keyframe` | 删除指定 `time_ms` 的时间关键帧 |
| `set_replay_paused` | 暂停或继续回放，不点击游戏窗口 |
| `play_path` | 播放当前相机路径。需要至少两个位置关键帧和两个时间关键帧 |
| `stop_path` | 停止路径播放并暂停回放 |
| `playback_status` | 返回是否正在播放、路径时间、录像时间戳和暂停状态 |
| `preview_keyframes` | 按关键帧跳转并摆好相机，合成一张带标签的故事板 PNG，并以 MCP image 返回 |
| `start_render` | 非阻塞开始渲染。默认 MP4、1920×1080、60 fps，输出到 ReplayMod 视频目录 |
| `render_status` | 返回 `idle` / `rendering` / `finished` / `failed`、进度、错误和 `output_path` |
| `cancel_render` | 取消正在进行的渲染 |

`time_ms` 是相机路径 / 成片时间轴位置。`timestamp_ms` 是录像时间戳。二者不要混用。

`preview_keyframes` 可传入 `time_ms` 列表或 `indices`。都不传时，按当前路径均匀抽取，默认 6 格，最多 9 格。默认格子大小 320×180。每格标注关键帧序号、路径 `time_ms`、录像时间戳和相机姿态。PNG 保存在 `replaymod-mcp/captures/`。

## 图像布局

默认 `face_size=256` 时，合成图为 1024×846：

1. 顶部信息栏：时间、坐标、yaw/pitch/roll/fov、版本、坐标约定。
2. 中间 4×2 图集：上排 `UP 上` / `NORTH 北` / `DOWN 下` / `CURRENT 当前视角`；下排 `WEST 西` / `SOUTH 南` / `EAST 东` / 读图说明。
3. 底部等距圆柱全景，从南开始，依次经过西、北、东。

拍摄六个面时临时把 FOV 设为 90，拍完后恢复原相机和 FOV。PNG 保存在游戏目录的 `replaymod-mcp/captures/`。

坐标约定：yaw `0` 朝南 / +Z，pitch `-90` 朝上，`+90` 朝下。

## 关键帧如何写入 ReplayMod

ReplayMod 没有公开 API。插件通过反射调用各版本 jar 中稳定存在的类：

- `ReplayModReplay.instance.getReplayHandler()`
- `ReplayHandler.doJump` / `spectateCamera` / `getCameraEntity` / `getReplayDuration`
- `CameraEntity.setCameraPosition` / `setCameraRotation` / `roll`
- `ReplayModSimplePathing.instance.getCurrentTimeline()`
- `SPTimeline.addPositionKeyframe` / `updatePositionKeyframe` / `removePositionKeyframe`
- `SPTimeline.addTimeKeyframe` / `updateTimeKeyframe` / `removeTimeKeyframe` / `getTimePath`
- `RealtimeTimelinePlayer.start` / `AbstractTimelinePlayer.isActive`
- `ReplaySender.setReplaySpeed`
- `VideoRenderer` / `RenderSettings` / `ReplayModRender.getVideoFolder`
- `TimelineSerialization.serialize` / `deserialize`

这些方法已在下载到的 41 个官方 ReplayMod jar 上用 `javap` 核对，覆盖 1.7.10-2.5.2、1.8-2.6.15、1.12.2-2.6.28、1.14.2/1.14.3 测试版、1.16.2/1.16.3 旧构建、1.17-2.6.12，以及 1.14.4 至 26.3 的现行构建。`RenderSettings` 构造参数个数因版本而异，插件按 19 / 21 / 22 参数构造，并默认使用 `MP4_CUSTOM`。

`addPositionKeyframe` 会把关键帧写进当前 `SPTimeline` 并 `pushChange`。ReplayMod 打开回放时就会建立这条当前时间轴；客户端关键帧时间轴每帧从 `getCurrentTimeline()` 读取标记。插件写入后会再列出关键帧，确认该时间点已经在位置时间轴上，并尽量刷新路径界面。自动保存会在撤销栈变化后把时间轴写进回放里的 `timelines.json`。测试时看到的空 `timelines.json` 只说明当时还没有写入关键帧，不代表写入接口不能保存。

`updatePositionKeyframe` 和 `updateTimeKeyframe` 只应用更改，不会自动 `pushChange`。插件在更新后会把返回的 Change 推入时间轴，以便 ReplayMod 自动保存能看到这次修改。

跳转前会先把回放速度设为 0，跳转后再保持暂停，避免播放中的回放越过目标时间。

ReplayMod 相机路径保存时间、位置和 yaw/pitch/roll，不保存 FOV。工具仍接受 `fov`：预览时尝试写入游戏选项，并记在 `replaymod-mcp/fov-sidecar.json`。

## 支持表

下表中的每一行都安装同一个 `replaymod-mcp.jar`。共用同一个 ReplayMod 下载包的小版本，也使用这一个插件 jar。

| Minecraft | 加载器 | ReplayMod | 插件产物 | 说明 |
|---|---|---|---|---|
| 1.7.10 | Forge | 1.7.10-2.5.2 | `replaymod-mcp.jar` | ReplayMod 仍提供 Forge 1.7.10。通用 jar 含 cpw.mods.fml 入口。SharedShaderPacks 未覆盖 1.7.10；本插件把它打进同一个 jar。 |
| 1.8 | Forge | 1.8-2.6.15 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.8.9 | Forge | 1.8.9-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.9.4 | Forge | 1.9.4-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.10.2 | Forge | 1.10.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.11 | Forge | 1.11-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.11.2 | Forge | 1.11.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.12 | Forge | 1.12-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.12.1 | Forge | 1.12.1-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.12.2 | Forge | 1.12.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.13.2 | Forge | 1.13.2-2.6.28 | `replaymod-mcp.jar` | 官方索引列出该版本，但 ReplayMod jar 下载返回 404。通用 jar 含 Forge 1.13.2 入口，未能对照官方 ReplayMod 二进制验证 hook。 |
| 1.14.2 | Fabric | 1.14.2-2.2.0-b2 | `replaymod-mcp.jar` | 已停更的 Fabric 测试版，官方下载页仍提供。该 ReplayMod jar 要求 Fabric Loader `>=0.4.0`，并使用旧字段 `requires`。通用 jar 同时声明 `requires`/`depends`，Loader 下限为 `>=0.4.0`。 |
| 1.14.3 | Fabric | 1.14.3-2.2.0-b6 | `replaymod-mcp.jar` | 已停更的 Fabric 测试版，官方下载页仍提供。该 ReplayMod jar 要求 Fabric Loader `>=0.4.0`，并使用旧字段 `requires`。通用 jar 同时声明 `requires`/`depends`，Loader 下限为 `>=0.4.0`。 |
| 1.14.4 | Fabric | 1.14.4-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.15.2 | Fabric | 1.15.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.16.1 | Fabric | 1.16.1-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.16.2 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.16.3 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.16.4 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.16.5 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.17 | Fabric | 1.17-2.6.12 | `replaymod-mcp.jar` | versions.json 列出 1.17-2.6.12；当前下载页主推 1.17.1。该 1.17 jar 的相机路径 API 已核对。安装同一个通用插件 jar。 |
| 1.17.1 | Fabric | 1.17.1-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.18 | Fabric | 1.18.1-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.18.1+1.18 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.18.1 | Fabric | 1.18.1-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.18.1+1.18 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.18.2 | Fabric | 1.18.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.19 | Fabric | 1.19-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.19.1 | Fabric | 1.19.1-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.19.2 | Fabric | 1.19.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.19.3 | Fabric | 1.19.3-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.19.4 | Fabric | 1.19.4-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.20 | Fabric | 1.20.1-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.20.1+1.20 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.20.1 | Fabric | 1.20.1-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.20.1+1.20 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.20.2 | Fabric | 1.20.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.20.3 | Fabric | 1.20.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.20.4+1.20.3 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.20.4 | Fabric | 1.20.4-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.20.4+1.20.3 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.20.6 | Fabric | 1.20.6-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.21 | Fabric | 1.21-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.1+1.21 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.1 | Fabric | 1.21-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.1+1.21 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.2 | Fabric | 1.21.2-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.3+1.21.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.3 | Fabric | 1.21.2-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.3+1.21.2 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.4 | Fabric | 1.21.4-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.21.5 | Fabric | 1.21.5-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 1.21.6 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.7 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.8 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.9 | Fabric | 1.21.10-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.10+1.21.9 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.10 | Fabric | 1.21.10-2.6.28 | `replaymod-mcp.jar` | 与 ReplayMod 下载分组 1.21.10+1.21.9 共用同一 ReplayMod 构建。安装同一个通用插件 jar。 |
| 1.21.11 | Fabric | 1.21.11-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 26.1 | Fabric | 26.1-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 26.2 | Fabric | 26.2-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |
| 26.3 | Fabric | 26.3-2.6.28 | `replaymod-mcp.jar` | 对应 ReplayMod 相机路径 API 已用 javap 核对。安装同一个通用插件 jar。 |

官方文档写明：1.12.2 及以下需要 Forge，1.14 及以上需要 Fabric。没有官方 NeoForge 构建。

没有哪个 ReplayMod 官方加载器世代因为“一个 jar 无法被识别”而被排除。Forge 1.7.10、Forge 1.8–1.12.2、Forge 1.13.2 和 Fabric 1.14.2–26.3 各自读取 jar 里属于自己的元数据。Quilt 没有验证。

## 未能作为公开支持版本处理的项目

- **1.13.2**：`versions.json` 列出 `1.13.2-2.6.28`，但 `https://minio.replaymod.com/replaymod/replaymod-1.13.2-2.6.28.jar` 返回 404，下载页没有 1.13.2，stable 分支的 `versions/1.13.2` 只有 `.gitkeep`。通用 jar 含 Forge 1.13.2 入口和 `mods.toml`，但不能把它当成已对照官方 ReplayMod 二进制验证过的 hook。
- **1.14.4-forge**：出现在 ReplayMod 源码和当前 Gradle 构建列表中。`root.gradle.kts` 生成 `versions.json` 时会排除 `1.14.4-forge`，下载页没有 Forge 1.14.4，对应 jar 也是 404。因此不把它当作公开支持版本，也不提供官方支持表条目。通用 jar 仍带有 Forge 1.13+ 入口；若以后出现可下载的 Forge ReplayMod，加载器可以识别该 jar，但本次没有官方 ReplayMod 二进制可核对。
- **NeoForge**：ReplayMod 没有官方 NeoForge 构建。通用 jar 不提供 NeoForge 入口，也不声称支持 NeoForge。

## 构建

需要 JDK 8。在仓库根目录运行：

```bash
./build.sh
```

脚本会编译共享核心、按加载器编译入口、运行不依赖游戏的测试，并在 `dist/` 生成一个通用插件 jar 和 stdio 代理。

`core/` 与 `bridge/` 是共享代码，`platform/` 是 Forge 1.7.10、Forge 1.8+、Fabric 入口，`universal/` 是打进同一个 jar 的加载器元数据。由于本环境无法为全部历史版本完成 ForgeGradle / Loom 反编译（26.3 的完整 Loom 构建还需要 Java 25），共享代码通过反射适配 MCP / SRG / intermediary / Mojang 名称，再打进这一个 jar。

## 测试

`./build.sh` 会运行：

- JSON 与关键帧解析
- 关键帧校验
- 全视角图像合成与 PNG 读写
- MCP 工具 schema
- MCP initialize / tools/list / tools/call
- 本机 HTTP `/health` 与 `/mcp`
- 版本字符串解析与 Forge 世代探测
- 跳转结果检查：成功跳转后状态和拍摄时间一致；跳转后时间不变则返回错误
- 调度锁：任务队列仍被占用时不在该锁内执行客户端工作，解锁后的 tick 再执行
- 关键帧写入后能被 `list_keyframes` 列出；写入后列不出来则返回错误
- 时间关键帧增删改查，以及 `apply_camera_path` 是否同时写入时间关键帧
- 路径播放、暂停和渲染参数校验 / 状态
- 故事板选帧、合成图尺寸、PNG 解码，以及 `preview_keyframes` 的 MCP image 返回
- 通用 jar 是否同时包含 Fabric / Forge 1.7.10 / Forge 1.8+ 入口和对应元数据，以及是否为 Java 8 字节码

这些测试不启动 Minecraft。

## 限制

- 本次构建环境没有启动任何 Minecraft / ReplayMod 客户端，因此没有在真实的 1.12.2 Forge + ReplayMod 2.6.28 或其他客户端里复测时间关键帧写入、路径播放、故事板截图、渲染导出或暂停后跳转。加载器能否在真实客户端里实例化对应入口，也还没有经过本轮游戏内启动验证。
- 截图依赖运行时反射读取帧缓冲。不同版本的 framebuffer / 窗口 API 名称不同，反射失败时 `capture_all_directions` 会返回错误，而不会假装拍到了画面。
- 1.7.10 和 1.8 已从 ReplayMod 当前 Gradle 构建列表注释掉，但官方下载仍然提供。通用 jar 包含这两个版本的 Forge 入口，并核对了对应 ReplayMod jar 的相机路径 API。
- 观察者关键帧可以列出，但不能通过本插件更新。
- 插件只在客户端工作，不需要 API key，也不捆绑 ReplayMod。
