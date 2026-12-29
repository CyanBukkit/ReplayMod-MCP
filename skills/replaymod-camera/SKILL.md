# ReplayMod 相机路径

在已打开的 ReplayMod 回放里，用 MCP 工具完成全视角观察、关键帧决策和相机路径写回。Codex、Claude、豆包以及其他能看图的文本模型都加载这一份 Skill。

## 何时使用

用户要求为 Minecraft ReplayMod 回放设计镜头、放置相机关键帧、或根据画面决定机位时使用。

## 连接

1. 确认游戏已加载对应版本的 ReplayMod，并且 `mods` 里有同一个 `replaymod-mcp.jar`。
2. MCP 地址默认是 `http://127.0.0.1:18765/mcp`。也可用 stdio 代理：`java -jar replaymod-mcp-stdio.jar`。
3. 先调用 `replay_status`。只有 `replay_open=true` 时才继续。

## 只用 MCP

观察、跳转、移动相机和写关键帧只能通过下面的 ReplayMod MCP 工具完成。

禁止用 Shell、本地文件或游戏目录来做这件事。不要读取或改写 `replay_recordings`、录像、`recording.tmcpr`、`latest.log`、`timelines.json`、mods 目录、配置文件，或 `replaymod-mcp/captures` 里的 PNG。`capture_all_directions` 的图像已经在工具结果里。

如果某个工具失败，报告该错误并停止。不要改去检查本地文件，也不要重试同一失败操作。

## 工作流

1. 调用 `replay_status` 和 `list_keyframes`。
2. 需要看别的时间时，调用一次 `seek_timeline`。成功后立刻再读 `replay_status`，确认 `current_time_ms` 已到达请求时间。允许约 100 ms 的数据包时间误差。
3. 调用一次 `capture_all_directions`，看返回的合成图。图中包含当前视角、上/北/下/西/南/东六个面，以及底部 360° 全景。
4. 根据这张图锁定镜头，决定关键帧：`time_ms`、世界坐标 `x y z`、`yaw` `pitch` `roll`。需要时加 `fov`。
5. 预览要少。同一轮决定里，`set_camera` 加再次拍摄最多 2 次。不要为了找机位反复换位置、反复拍摄。
6. 关键帧一旦决定，立刻用 `add_keyframe` 逐个写入，或用 `apply_camera_path` 一次写入整条路径。不要只把候选关键帧留在回复里。
7. 写入后调用 `list_keyframes`，确认这些时间点已经在 ReplayMod 位置时间轴上。然后最多再拍摄 1 次做核对。
8. 需要改已有关键帧时用 `update_keyframe`；删除用 `remove_keyframe`。

停止条件：

- `seek_timeline` 或带 `time_ms` 的 `set_camera` 返回错误时，停止并报告。
- 调用后 `current_time_ms` 没有到达请求时间时，停止并报告，不要再次跳转或继续预览。
- 预览次数用完后，必须写入已经决定的关键帧，或者停止并说明还缺什么。不要继续拍摄。

## 坐标约定

- 时间单位是回放时间轴毫秒。
- yaw `0` 朝南 / +Z，`90` 朝西 / -X，`180` 朝北 / -Z，`-90` 或 `270` 朝东 / +X。
- pitch `-90` 朝上，`+90` 朝下。
- ReplayMod 相机路径保存位置和 yaw/pitch/roll。FOV 不是 ReplayMod 路径属性；插件会把 FOV 记在旁路文件里，并在预览时尝试应用到游戏选项。模型仍然只通过 MCP 工具读写，不要自己去打开那个旁路文件。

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

不要编造未从工具返回的坐标。写入前确认回放仍处于打开状态。写入成功后，关键帧应出现在 ReplayMod 客户端的位置时间轴上。
