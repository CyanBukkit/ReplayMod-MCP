# ReplayMod 相机路径

在已打开的 ReplayMod 回放里，用 MCP 工具完成全视角观察、关键帧决策、时间关键帧、路径核对、播放和渲染。Codex、Claude、豆包以及其他能看图的文本模型都加载这一份 Skill。

## 何时使用

用户要求为 Minecraft ReplayMod 回放设计镜头、放置相机关键帧、预览路径、播放路径，或导出视频时使用。

## 连接

1. 确认游戏已加载对应版本的 ReplayMod，并且 `mods` 里有同一个 `replaymod-mcp.jar`。
2. MCP 地址默认是 `http://127.0.0.1:18765/mcp`。也可用 stdio 代理：`java -jar replaymod-mcp-stdio.jar`。
3. 先调用 `replay_status`。只有 `replay_open=true` 时才继续。

## 只用 MCP

观察、跳转、移动相机、写关键帧、播放和渲染只能通过下面的 ReplayMod MCP 工具完成。

禁止用 Shell、本地文件或游戏目录来做这件事。不要读取或改写 `replay_recordings`、录像、`recording.tmcpr`、`latest.log`、`timelines.json`、mods 目录、配置文件，或 `replaymod-mcp/captures` 里的 PNG。`capture_all_directions` 和 `preview_keyframes` 的图像已经在工具结果里。

禁止点击、聚焦或自动化 Minecraft 窗口，也不要请求桌面控制权限。暂停、播放、跳转和渲染都走 MCP。

如果某个工具失败，报告该错误并停止。不要改去检查本地文件，也不要重试同一失败操作。

## 时间约定

- `time_ms` 是相机路径 / 成片时间轴上的位置，单位毫秒。
- `timestamp_ms` 是录像里的回放时间戳，单位毫秒。
- 这两个值不是同一个时钟。路径可以停留、跳过或相对录像变速。
- 没有单独给出 `timestamp_ms` 时，实时路径使用 `timestamp_ms = time_ms`。

ReplayMod 要播放或渲染相机路径，必须同时有位置关键帧和时间关键帧。只写位置关键帧时，时间轴上可能看得到白色 `+`，但路径不能正常播放或导出。

## 工作流

1. 调用 `replay_status`、`list_keyframes` 和 `list_time_keyframes`。
2. 需要看别的时间时，调用一次 `seek_timeline`。成功后立刻再读 `replay_status`，确认 `current_time_ms` 已到达请求时间。允许约 100 ms 的数据包时间误差。
3. 调用一次 `capture_all_directions`，看返回的合成图。图中包含当前视角、上/北/下/西/南/东六个面，以及底部 360° 全景。
4. 根据这张图锁定镜头，决定关键帧：`time_ms`、世界坐标 `x y z`、`yaw` `pitch` `roll`。需要时加 `fov`。若该路径时间应对应另一个录像时间，再给出 `timestamp_ms`。
5. 预览要少。同一轮决定里，`set_camera` 加再次拍摄最多 2 次。不要为了找机位反复换位置、反复拍摄。
6. 关键帧一旦决定，立刻写入。优先用一次 `apply_camera_path` 同时写入位置关键帧和时间关键帧。也可以逐个 `add_keyframe`，再补 `add_time_keyframe`。不要只把候选关键帧留在回复里。
7. 写入后调用 `list_keyframes` 和 `list_time_keyframes`，确认位置时间轴和时间轴都已有对应标记。
8. 然后只调用一次 `preview_keyframes`，用返回的一张故事板图核对整条相机运动。不要再循环 `set_camera` 加 `capture_all_directions` 去逐帧检查。
9. 需要改已有关键帧时用 `update_keyframe` / `update_time_keyframe`；删除用 `remove_keyframe` / `remove_time_keyframe`。
10. 用户要求预览播放时，调用 `play_path`，需要时用 `playback_status` 查看，结束时用 `stop_path`。暂停或继续回放用 `set_replay_paused`。
11. 用户要求导出视频时，调用 `start_render`，然后轮询 `render_status`，直到 `finished` 或 `failed`。成功后报告 `output_path`。失败时报告 `error`，例如缺少 FFmpeg。不要改去操作渲染界面。

停止条件：

- `seek_timeline` 或带 `time_ms` 的 `set_camera` 返回错误时，停止并报告。
- 调用后 `current_time_ms` 没有到达请求时间时，停止并报告，不要再次跳转或继续预览。
- 预览次数用完后，必须写入已经决定的关键帧，或者停止并说明还缺什么。不要继续拍摄。
- `preview_keyframes`、`play_path` 或 `start_render` 失败时，停止并报告，不要改用窗口操作。

## 坐标约定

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
- `apply_camera_path`：`keyframes`，可选 `time_keyframes`，可选 `write_time_keyframes`（默认 true）
- `list_time_keyframes`
- `add_time_keyframe`：`time_ms`，`timestamp_ms`
- `update_time_keyframe`：`time_ms`，`timestamp_ms`
- `remove_time_keyframe`：`time_ms`
- `set_replay_paused`：`paused`
- `play_path`：可选 `from_ms`
- `stop_path`
- `playback_status`
- `preview_keyframes`：可选 `time_ms` 列表、`indices`、`max_frames`、`tile_width`、`tile_height`
- `start_render`：可选 `width`、`height`、`fps`、`bitrate`、`output_filename`
- `render_status`
- `cancel_render`

不要编造未从工具返回的坐标。写入前确认回放仍处于打开状态。写入成功后，位置关键帧应出现在 ReplayMod 位置时间轴上，时间关键帧应出现在绿色沙漏时间轴上。
