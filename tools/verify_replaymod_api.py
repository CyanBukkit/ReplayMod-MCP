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
        out = subprocess.check_output(["javap", "-classpath", path, "-public", cls], stderr=subprocess.STDOUT, text=True)
        if member not in out:
            print("  MISSING", cls, member)
            failed += 1
print("checked", checked, "ReplayMod jars;", "failures", failed)
sys.exit(1 if failed else 0)
