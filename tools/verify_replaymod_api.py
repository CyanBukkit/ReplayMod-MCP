#!/usr/bin/env python3
"""Check that downloaded ReplayMod jars still expose the camera-path API the addon hooks."""
import os
import subprocess
import sys

REQUIRED = [
    ("com.replaymod.simplepathing.SPTimeline", "addPositionKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "updatePositionKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "removePositionKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "getPositionPath"),
    ("com.replaymod.simplepathing.SPTimeline", "addTimeKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "updateTimeKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "removeTimeKeyframe"),
    ("com.replaymod.simplepathing.SPTimeline", "getTimePath"),
    ("com.replaymod.simplepathing.SPTimeline", "isTimeKeyframe"),
    ("com.replaymod.pathing.properties.TimestampProperty", "PROPERTY"),
    ("com.replaymod.pathing.player.RealtimeTimelinePlayer", "start"),
    ("com.replaymod.pathing.player.AbstractTimelinePlayer", "isActive"),
    ("com.replaymod.pathing.player.AbstractTimelinePlayer", "getFuture"),
    ("com.replaymod.render.rendering.VideoRenderer", "renderVideo"),
    ("com.replaymod.render.rendering.VideoRenderer", "getFramesDone"),
    ("com.replaymod.render.rendering.VideoRenderer", "getTotalFrames"),
    ("com.replaymod.render.rendering.VideoRenderer", "cancel"),
    ("com.replaymod.render.RenderSettings", "getOutputFile"),
    ("com.replaymod.render.ReplayModRender", "getVideoFolder"),
    ("com.replaymod.replay.ReplaySender", "setReplaySpeed"),
    ("com.replaymod.replaystudio.pathing.serialize.TimelineSerialization", "serialize"),
    ("com.replaymod.simplepathing.ReplayModSimplePathing", "getCurrentTimeline"),
    ("com.replaymod.replay.ReplayHandler", "getCameraEntity"),
    ("com.replaymod.replay.ReplayHandler", "doJump"),
    ("com.replaymod.replay.ReplayHandler", "spectateCamera"),
    ("com.replaymod.replay.camera.CameraEntity", "setCameraPosition"),
    ("com.replaymod.replay.camera.CameraEntity", "setCameraRotation"),
    ("com.replaymod.replay.ReplayModReplay", "getReplayHandler"),
    ("com.replaymod.replay.ReplaySender", "currentTimeStamp"),
    ("com.replaymod.pathing.properties.CameraProperties", "POSITION"),
]

jar_dir = sys.argv[1] if len(sys.argv) > 1 else "/tmp/rmjars"
if not os.path.isdir(jar_dir):
    print("no ReplayMod jars at", jar_dir)
    sys.exit(0)

failed = 0
checked = 0
for name in sorted(os.listdir(jar_dir)):
    if not name.endswith(".jar"):
        continue
    path = os.path.join(jar_dir, name)
    checked += 1
    print("checking", name)
    for cls, member in REQUIRED:
        try:
            out = subprocess.check_output(["javap", "-classpath", path, "-public", cls], stderr=subprocess.STDOUT, text=True)
        except subprocess.CalledProcessError as error:
            print("  MISSING class", cls, "for", member)
            print(error.output)
            failed += 1
            continue
        if member not in out:
            print("  MISSING", cls, member)
            failed += 1
print("checked", checked, "ReplayMod jars;", "failures", failed)
sys.exit(1 if failed else 0)
