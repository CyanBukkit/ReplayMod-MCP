#!/usr/bin/env python3
import json
import os
import sys
import zipfile

dist = sys.argv[1]
index = json.load(open(os.path.join(dist, "index.json"), encoding="utf-8"))
errors = []
for name in index["artifacts"]:
    path = os.path.join(dist, name)
    if not os.path.isfile(path):
        errors.append("missing " + name)
        continue
    with zipfile.ZipFile(path) as zf:
        names = set(zf.namelist())
        if "com/replaymodmcp/core/ReplayModMcpClient.class" not in names:
            errors.append(name + " missing core client")
        if "com/replaymodmcp/bridge/ReplayModBridge.class" not in names:
            errors.append(name + " missing bridge")
        if "replaymodmcp-target.json" not in names:
            errors.append(name + " missing target metadata")
            continue
        meta = json.loads(zf.read("replaymodmcp-target.json").decode("utf-8"))
        if meta["loader"] == "fabric":
            if "fabric.mod.json" not in names:
                errors.append(name + " missing fabric.mod.json")
            if "com/replaymodmcp/fabric/ReplayModMcpFabric.class" not in names:
                errors.append(name + " missing fabric entry")
        elif meta["minecraft"] == "1.7.10":
            if "mcmod.info" not in names:
                errors.append(name + " missing mcmod.info")
            if "com/replaymodmcp/forge/ReplayModMcpForge1710.class" not in names:
                errors.append(name + " missing 1.7.10 entry")
        elif meta["minecraft"] == "1.13.2":
            if "mods.toml" not in names:
                errors.append(name + " missing mods.toml")
            if "com/replaymodmcp/forge/ReplayModMcpForge113.class" not in names:
                errors.append(name + " missing 1.13.2 entry")
        else:
            if "mcmod.info" not in names:
                errors.append(name + " missing mcmod.info")
            if "com/replaymodmcp/forge/ReplayModMcpForge.class" not in names:
                errors.append(name + " missing forge entry")
        if any(n.startswith("cpw/") or n.startswith("net/minecraftforge/") or n.startswith("net/fabricmc/") for n in names):
            errors.append(name + " accidentally packaged loader stubs")

stdio = os.path.join(dist, "replaymod-mcp-stdio.jar")
if not os.path.isfile(stdio):
    errors.append("missing stdio jar")

if errors:
    print("artifact verification failed:")
    for error in errors:
        print(" -", error)
    sys.exit(1)
print("verified", len(index["artifacts"]), "addon jars + stdio")
