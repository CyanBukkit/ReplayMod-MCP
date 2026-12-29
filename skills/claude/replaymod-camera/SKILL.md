# ReplayMod 相机路径

在已打开的 ReplayMod 回放里，用 MCP 工具完成全视角观察、关键帧决策和相机路径写回。适用于 Claude 以及其他能看图的文本模型。

## 何时使用

用户要求为 Minecraft ReplayMod 回放设计镜头、放置相机关键帧、或根据画面决定机位时使用。

## 连接

1. 确认游戏已加载对应版本的 ReplayMod，并且 `mods` 里有同一个 `replaymod-mcp.jar`。
2. MCP 地址默认是 `http://127.0.0.1:18765/mcp`。也可用 stdio 代理：`java -jar replaymod-mcp-stdio.jar`。
3. 先调用 `replay_status`。只有 `replay_open=true` 时才继续。

## 工作流

1. `seek_timeline` 跳到要观察的时间。
2. `capture_all_directions` 获取一张带标签的全视角压缩图。图中包含当前视角、上/北/下/西/南/东六个面，以及底部 360° 全景。
3. 根据图像决定关键帧：`time_ms`、世界坐标 `x y z`、`yaw` `pitch` `roll`。需要时加 `fov`。
4. 用 `add_keyframe` 逐个写入，或用 `apply_camera_path` 一次写入整条路径。
5. 需要改已有关键帧时用 `update_keyframe`；删除用 `remove_keyframe`；查看用 `list_keyframes`。
6. 再次 `capture_all_directions` 检查构图，直到路径可用。

## 坐标约定

- 时间单位是回放时间轴毫秒。
- yaw `0` 朝南 / +Z，`90` 朝西 / -X，`180` 朝北 / -Z，`-90` 或 `270` 朝东 / +X。
- pitch `-90` 朝上，`+90` 朝下。
- ReplayMod 相机路径保存位置和 yaw/pitch/roll。FOV 不是 ReplayMod 路径属性；插件会把 FOV 记在旁路文件里，并在预览时尝试应用到游戏选项。

## 工具

- `replay_status`
- `capture_all_directions`
- `seek_timeline`
- `set_camera`
- `list_keyframes`
- `add_keyframe`
- `update_keyframe`
- `remove_keyframe`
- `apply_camera_path`

不要编造未从工具返回的坐标。写入前确认回放仍处于打开状态。
