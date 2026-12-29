#!/usr/bin/env python3
import json
import os
import sys
import zipfile

dist = sys.argv[1]
index = json.load(open(os.path.join(dist, "index.json"), encoding="utf-8"))
errors = []

jar_name = index.get("jar", "replaymod-mcp.jar")
path = os.path.join(dist, jar_name)
if not os.path.isfile(path):
    errors.append("missing " + jar_name)
else:
    with zipfile.ZipFile(path) as zf:
        names = set(zf.namelist())
        required = [
            "com/replaymodmcp/core/ReplayModMcpClient.class",
            "com/replaymodmcp/core/AddonBootstrap.class",
            "com/replaymodmcp/bridge/ReplayModBridge.class",
            "com/replaymodmcp/detect/ForgeEra.class",
            "com/replaymodmcp/detect/VersionDetection.class",
            "com/replaymodmcp/fabric/ReplayModMcpFabric.class",
            "com/replaymodmcp/forge/ReplayModMcpForge1710.class",
            "com/replaymodmcp/forge/ForgeEntrypoint.class",
            "com/replaymodmcp/forge/LegacyTickHandler.class",
            "com/replaymodmcp/forge/ModernTickHandler.class",
            "fabric.mod.json",
            "mcmod.info",
            "META-INF/mods.toml",
            "replaymodmcp-universal.json",
        ]
        for item in required:
            if item not in names:
                errors.append(jar_name + " missing " + item)
        if any(n.startswith("cpw/") or n.startswith("net/minecraftforge/") or n.startswith("net/fabricmc/") or n.startswith("net/neoforged/") for n in names):
            errors.append(jar_name + " accidentally packaged loader stubs")
        leftover = [n for n in names if n.startswith("com/replaymodmcp/forge/ReplayModMcpForge.class") or n.startswith("com/replaymodmcp/forge/ReplayModMcpForge113.class")]
        if leftover:
            errors.append(jar_name + " still contains per-era Forge entries: " + ", ".join(leftover))
        for name in names:
            if not name.endswith(".class"):
                continue
            data = zf.read(name)
            if len(data) < 8:
                errors.append(name + " is not a class file")
                continue
            major = (data[6] << 8) | data[7]
            if major != 52:
                errors.append(name + " is not Java 8 bytecode (major=" + str(major) + ")")
        fabric = json.loads(zf.read("fabric.mod.json").decode("utf-8"))
        if fabric.get("entrypoints", {}).get("client") != ["com.replaymodmcp.fabric.ReplayModMcpFabric"]:
            errors.append("fabric.mod.json client entry is wrong")
        loader_req = None
        if isinstance(fabric.get("depends"), dict):
            loader_req = fabric["depends"].get("fabricloader")
        if loader_req is None and isinstance(fabric.get("requires"), dict):
            loader_req = fabric["requires"].get("fabricloader")
        if loader_req != ">=0.4.0":
            errors.append("fabric.mod.json must accept Fabric Loader 0.4.0 used by 1.14.2/1.14.3")
        if isinstance(fabric.get("depends"), dict) and "minecraft" in fabric["depends"]:
            errors.append("fabric.mod.json must not pin one Minecraft version")
        mcmod = zf.read("mcmod.info").decode("utf-8")
        if '"modid": "replaymodmcp"' not in mcmod:
            errors.append("mcmod.info missing modid")
        if "mcversion" in mcmod:
            errors.append("mcmod.info must not pin one Minecraft version")
        mods_toml = zf.read("META-INF/mods.toml").decode("utf-8")
        if 'modId = "replaymodmcp"' not in mods_toml:
            errors.append("mods.toml missing modId")
        if 'versionRange = "[1.13,)"' not in mods_toml:
            errors.append("mods.toml must accept Forge 1.13+")

stdio = os.path.join(dist, "replaymod-mcp-stdio.jar")
if not os.path.isfile(stdio):
    errors.append("missing stdio jar")

mod_jars = [name for name in os.listdir(dist) if name.endswith(".jar") and name != "replaymod-mcp-stdio.jar"]
if mod_jars != [jar_name]:
    errors.append("dist must contain exactly one addon jar, found: " + ", ".join(sorted(mod_jars)))

if errors:
    print("artifact verification failed:")
    for error in errors:
        print(" -", error)
    sys.exit(1)
print("verified universal addon jar + stdio")
