# ReplayMod MCP 插件

这是一个客户端插件：在 ReplayMod 回放打开时启动本机 MCP 服务，让能看图的文本模型观察全视角画面，决定关键帧时间、坐标和相机角度，再写回 ReplayMod 相机路径。

本仓库不包含 ReplayMod 本体。请先安装对应版本的 ReplayMod，再安装下表中的插件 jar。

## 工作流

1. 打开 ReplayMod 回放。
2. 插件在 `http://127.0.0.1:18765/mcp` 提供 MCP。
3. 模型调用 `capture_all_directions`，得到一张带标签的全视角压缩图。
4. 模型根据图像决定 `time_ms`、`x/y/z`、`yaw/pitch/roll`。
5. 模型用 `add_keyframe` 或 `apply_camera_path` 写回 ReplayMod 相机路径。

Codex、Claude、豆包的 Skill 分别在：

- `skills/codex/replaymod-camera/SKILL.md`
- `skills/claude/replaymod-camera/SKILL.md`
- `skills/doubao/replaymod-camera/SKILL.md`

其他能看图的文本模型也可以直接调用同一组 MCP 工具。不需要 API key。

## 安装

1. 按 ReplayMod 官方要求安装加载器：1.12.2 及以下用 Forge，1.14 及以上用 Fabric。
2. 把对应 ReplayMod jar 放进 `mods`。
3. 把下表中与你的 Minecraft 版本匹配的 `replaymod-mcp-*-*.jar` 也放进 `mods`。
4. 启动游戏并打开一个回放。日志里应出现 `[ReplayMod MCP] listening on http://127.0.0.1:18765/mcp`。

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

- Codex：把 `skills/codex/replaymod-camera` 放到 Codex 的 skills 目录。
- Claude：把 `skills/claude/replaymod-camera` 放到 Claude 的 skills 目录。
- 豆包：把 `skills/doubao/replaymod-camera` 作为技能/提示词目录加载。

三个 Skill 使用同一套工具名和工作流，不绑定某一家模型。

## MCP 工具

| 工具 | 作用 |
|---|---|
| `replay_status` | 回放是否打开、当前时间、时长、相机姿态、版本和 MCP 地址 |
| `capture_all_directions` | 拍摄当前视角和六个方向，合成一张带标签的图，保存 PNG，并以 MCP image 返回 |
| `seek_timeline` | 跳到指定 `time_ms` |
| `set_camera` | 移动相机，不写关键帧；可选先跳时间 |
| `list_keyframes` | 列出 ReplayMod 相机路径关键帧 |
| `add_keyframe` | 新增位置关键帧 |
| `update_keyframe` | 更新已有位置关键帧 |
| `remove_keyframe` | 删除指定时间的位置关键帧 |
| `apply_camera_path` | 用一组关键帧替换当前相机路径 |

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

这些方法已在下载到的 41 个官方 ReplayMod jar 上用 `javap` 核对，覆盖 1.7.10-2.5.2、1.8-2.6.15、1.12.2-2.6.28、1.14.2/1.14.3 测试版、1.16.2/1.16.3 旧构建、1.17-2.6.12，以及 1.14.4 至 26.3 的现行构建。

`updatePositionKeyframe` 只应用更改，不会自动 `pushChange`。插件在更新后会把返回的 Change 推入时间轴，以便 ReplayMod 自动保存能看到这次修改。

ReplayMod 相机路径保存时间、位置和 yaw/pitch/roll，不保存 FOV。工具仍接受 `fov`：预览时尝试写入游戏选项，并记在 `replaymod-mcp/fov-sidecar.json`。

## 支持表

请只安装与当前 Minecraft 版本对应的插件 jar。共用同一个 ReplayMod 下载包的小版本，也各自有一份插件 jar，因为 Fabric 元数据要声明具体游戏版本。

| Minecraft | 加载器 | ReplayMod | 插件产物 | 说明 |
|---|---|---|---|---|
| 1.7.10 | Forge | 1.7.10-2.5.2 | `replaymod-mcp-1.7.10-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.8 | Forge | 1.8-2.6.15 | `replaymod-mcp-1.8-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.8.9 | Forge | 1.8.9-2.6.28 | `replaymod-mcp-1.8.9-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.9.4 | Forge | 1.9.4-2.6.28 | `replaymod-mcp-1.9.4-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.10.2 | Forge | 1.10.2-2.6.28 | `replaymod-mcp-1.10.2-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.11 | Forge | 1.11-2.6.28 | `replaymod-mcp-1.11-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.11.2 | Forge | 1.11.2-2.6.28 | `replaymod-mcp-1.11.2-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.12 | Forge | 1.12-2.6.28 | `replaymod-mcp-1.12-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.12.1 | Forge | 1.12.1-2.6.28 | `replaymod-mcp-1.12.1-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.12.2 | Forge | 1.12.2-2.6.28 | `replaymod-mcp-1.12.2-forge.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.13.2 | Forge | 1.13.2-2.6.28 | `replaymod-mcp-1.13.2-forge.jar` | 官方索引列出 1.13.2-2.6.28，但 jar 下载返回 404，下载页未列出。插件 jar 已构建，未能对照官方 ReplayMod 二进制验证 hook。 |
| 1.14.2 | Fabric | 1.14.2-2.2.0-b2 | `replaymod-mcp-1.14.2-fabric.jar` | 官方下载页仍提供该已停更 Fabric 测试版。相机路径 API 已核对该 ReplayMod jar。 |
| 1.14.3 | Fabric | 1.14.3-2.2.0-b6 | `replaymod-mcp-1.14.3-fabric.jar` | 官方下载页仍提供该已停更 Fabric 测试版。相机路径 API 已核对该 ReplayMod jar。 |
| 1.14.4 | Fabric | 1.14.4-2.6.28 | `replaymod-mcp-1.14.4-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.15.2 | Fabric | 1.15.2-2.6.28 | `replaymod-mcp-1.15.2-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.16.1 | Fabric | 1.16.1-2.6.28 | `replaymod-mcp-1.16.1-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.16.2 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp-1.16.2-fabric.jar` | 当前下载页把 1.16.2–1.16.5 合成一个 ReplayMod 包（1.16.4-2.6.28）。versions.json 仍列出旧版 1.16.2-2.4.4，该旧 jar 的相机路径 API 也已核对。 |
| 1.16.3 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp-1.16.3-fabric.jar` | 当前下载页把 1.16.2–1.16.5 合成一个 ReplayMod 包（1.16.4-2.6.28）。versions.json 仍列出旧版 1.16.3-2.4.5，该旧 jar 的相机路径 API 也已核对。 |
| 1.16.4 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp-1.16.4-fabric.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.16.5 | Fabric | 1.16.4-2.6.28 | `replaymod-mcp-1.16.5-fabric.jar` | 与 ReplayMod 下载分组 1.16.5+1.16.4+1.16.3+1.16.2 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.17 | Fabric | 1.17-2.6.12 | `replaymod-mcp-1.17-fabric.jar` | versions.json 列出 1.17-2.6.12；当前下载页主推 1.17.1。该 1.17 jar 的相机路径 API 已核对。 |
| 1.17.1 | Fabric | 1.17.1-2.6.28 | `replaymod-mcp-1.17.1-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.18 | Fabric | 1.18.1-2.6.28 | `replaymod-mcp-1.18-fabric.jar` | 与 ReplayMod 下载分组 1.18.1+1.18 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.18.1 | Fabric | 1.18.1-2.6.28 | `replaymod-mcp-1.18.1-fabric.jar` | 与 ReplayMod 下载分组 1.18.1+1.18 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.18.2 | Fabric | 1.18.2-2.6.28 | `replaymod-mcp-1.18.2-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.19 | Fabric | 1.19-2.6.28 | `replaymod-mcp-1.19-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.19.1 | Fabric | 1.19.1-2.6.28 | `replaymod-mcp-1.19.1-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.19.2 | Fabric | 1.19.2-2.6.28 | `replaymod-mcp-1.19.2-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.19.3 | Fabric | 1.19.3-2.6.28 | `replaymod-mcp-1.19.3-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.19.4 | Fabric | 1.19.4-2.6.28 | `replaymod-mcp-1.19.4-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.20 | Fabric | 1.20.1-2.6.28 | `replaymod-mcp-1.20-fabric.jar` | 与 ReplayMod 下载分组 1.20.1+1.20 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.20.1 | Fabric | 1.20.1-2.6.28 | `replaymod-mcp-1.20.1-fabric.jar` | 与 ReplayMod 下载分组 1.20.1+1.20 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.20.2 | Fabric | 1.20.2-2.6.28 | `replaymod-mcp-1.20.2-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.20.3 | Fabric | 1.20.4-2.6.28 | `replaymod-mcp-1.20.3-fabric.jar` | 与 ReplayMod 下载分组 1.20.4+1.20.3 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.20.4 | Fabric | 1.20.4-2.6.28 | `replaymod-mcp-1.20.4-fabric.jar` | 与 ReplayMod 下载分组 1.20.4+1.20.3 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.20.6 | Fabric | 1.20.6-2.6.28 | `replaymod-mcp-1.20.6-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.21 | Fabric | 1.21-2.6.28 | `replaymod-mcp-1.21-fabric.jar` | 与 ReplayMod 下载分组 1.21.1+1.21 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.1 | Fabric | 1.21-2.6.28 | `replaymod-mcp-1.21.1-fabric.jar` | 与 ReplayMod 下载分组 1.21.1+1.21 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.2 | Fabric | 1.21.2-2.6.28 | `replaymod-mcp-1.21.2-fabric.jar` | 与 ReplayMod 下载分组 1.21.3+1.21.2 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.3 | Fabric | 1.21.2-2.6.28 | `replaymod-mcp-1.21.3-fabric.jar` | 与 ReplayMod 下载分组 1.21.3+1.21.2 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.4 | Fabric | 1.21.4-2.6.28 | `replaymod-mcp-1.21.4-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.21.5 | Fabric | 1.21.5-2.6.28 | `replaymod-mcp-1.21.5-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 1.21.6 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp-1.21.6-fabric.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.7 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp-1.21.7-fabric.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.8 | Fabric | 1.21.7-2.6.28 | `replaymod-mcp-1.21.8-fabric.jar` | 与 ReplayMod 下载分组 1.21.8+1.21.7+1.21.6 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.9 | Fabric | 1.21.10-2.6.28 | `replaymod-mcp-1.21.9-fabric.jar` | 与 ReplayMod 下载分组 1.21.10+1.21.9 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.10 | Fabric | 1.21.10-2.6.28 | `replaymod-mcp-1.21.10-fabric.jar` | 与 ReplayMod 下载分组 1.21.10+1.21.9 共用同一 ReplayMod 构建。插件按 Minecraft 小版本单独打包。 |
| 1.21.11 | Fabric | 1.21.11-2.6.28 | `replaymod-mcp-1.21.11-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 26.1 | Fabric | 26.1-2.6.28 | `replaymod-mcp-26.1-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 26.2 | Fabric | 26.2-2.6.28 | `replaymod-mcp-26.2-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |
| 26.3 | Fabric | 26.3-2.6.28 | `replaymod-mcp-26.3-fabric.jar` | 插件 jar 已构建。对应 ReplayMod 相机路径 API 已用 javap 核对。 |

官方文档写明：1.12.2 及以下需要 Forge，1.14 及以上需要 Fabric。没有官方 NeoForge 构建。

## 未能作为公开支持版本处理的项目

- **1.13.2**：`versions.json` 列出 `1.13.2-2.6.28`，但 `https://minio.replaymod.com/replaymod/replaymod-1.13.2-2.6.28.jar` 返回 404，下载页没有 1.13.2，stable 分支的 `versions/1.13.2` 只有 `.gitkeep`。插件仍生成了 `replaymod-mcp-1.13.2-forge.jar`，但不能把它当成已对照官方 ReplayMod 二进制验证过的 hook。
- **1.14.4-forge**：出现在 ReplayMod 源码和当前 Gradle 构建列表中。`root.gradle.kts` 生成 `versions.json` 时会排除 `1.14.4-forge`，下载页没有 Forge 1.14.4，对应 jar 也是 404。因此不把它当作公开支持版本，也不提供官方支持表条目。
- **NeoForge**：ReplayMod 没有官方 NeoForge 构建。

## 构建

需要 JDK 8。在仓库根目录运行：

```bash
./build.sh
```

脚本会编译共享核心、按加载器编译入口、运行不依赖游戏的测试，并在 `dist/` 生成各版本 jar 和 stdio 代理。

工程结构与 ReplayMod 一样按版本拆分：`core/` 与 `bridge/` 是共享代码，`platform/` 是 Forge 1.7.10、Forge 1.8–1.12.2、Forge 1.13.2、Fabric 入口，`versions/<minecraft>/` 是各版本元数据项目。由于本环境无法为全部历史版本完成 ForgeGradle / Loom 反编译（26.3 的完整 Loom 构建还需要 Java 25），共享代码通过反射适配 MCP / SRG / intermediary / Mojang 名称，再打进各版本 jar。

## 测试

`./build.sh` 会运行：

- JSON 与关键帧解析
- 关键帧校验
- 全视角图像合成与 PNG 读写
- MCP 工具 schema
- MCP initialize / tools/list / tools/call
- 本机 HTTP `/health` 与 `/mcp`

这些测试不启动 Minecraft。

## 限制

- 本次构建环境没有启动任何 Minecraft / ReplayMod 客户端，因此没有进行游戏内截图、跳转或关键帧写入实测。
- 截图依赖运行时反射读取帧缓冲。不同版本的 framebuffer / 窗口 API 名称不同，反射失败时 `capture_all_directions` 会返回错误，而不会假装拍到了画面。
- 1.7.10 和 1.8 已从 ReplayMod 当前 Gradle 构建列表注释掉，但官方下载仍然提供。插件为这两个版本生成了 Forge jar，并核对了对应 ReplayMod jar 的相机路径 API。
- 观察者关键帧可以列出，但不能通过本插件更新。
- 插件只在客户端工作，不需要 API key，也不捆绑 ReplayMod。
