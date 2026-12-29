#!/usr/bin/env python3
import json
import os
import shutil
import sys
import zipfile

root, build, dist = sys.argv[1:4]
matrix = json.load(open(os.path.join(root, "versions", "matrix.json"), encoding="utf-8"))
addon_version = matrix["addonVersion"]

ENTRY_CLASS = {
    "forge1710": ("build/forge1710", "com.replaymodmcp.forge.ReplayModMcpForge1710"),
    "forge": ("build/forge", "com.replaymodmcp.forge.ReplayModMcpForge"),
    "forge113": ("build/forge113", "com.replaymodmcp.forge.ReplayModMcpForge113"),
    "fabric": ("build/fabric", "com.replaymodmcp.fabric.ReplayModMcpFabric"),
}


def add_tree(zf, folder, prefix=""):
    for dirpath, _, filenames in os.walk(folder):
        for name in filenames:
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, folder)
            zf.write(path, os.path.join(prefix, rel) if prefix else rel)


def write_version_project(target):
    mc = target["mc"]
    project = os.path.join(root, "versions", mc)
    resources = os.path.join(project, "src", "main", "resources")
    os.makedirs(resources, exist_ok=True)
    meta = {
        "minecraft": mc,
        "loader": target["loader"],
        "replaymod": target["replaymod"],
        "group": target["group"],
        "entrypoint": target["entrypoint"],
        "artifact": "replaymod-mcp-%s-%s.jar" % (mc, target["loader"]),
        "publicDownload": target.get("publicDownload", True),
        "note": target.get("note", ""),
    }
    with open(os.path.join(project, "project.json"), "w", encoding="utf-8") as fh:
        json.dump(meta, fh, indent=2, ensure_ascii=False)
        fh.write("\n")
    if target["loader"] == "forge":
        if target["entrypoint"] == "forge113":
            mods_toml = """modLoader="javafml"
loaderVersion="[24,)"
license="MIT"

[[mods]]
modId="replaymodmcp"
version="%s"
displayName="ReplayMod MCP"
authors="ReplayMod MCP"
description='''Client-side MCP bridge for ReplayMod camera paths.'''

[[dependencies.replaymodmcp]]
modId="forge"
mandatory=true
versionRange="[24,)"
ordering="NONE"
side="CLIENT"

[[dependencies.replaymodmcp]]
modId="minecraft"
mandatory=true
versionRange="[1.13.2]"
ordering="NONE"
side="CLIENT"
""" % addon_version
            with open(os.path.join(resources, "mods.toml"), "w", encoding="utf-8") as fh:
                fh.write(mods_toml)
            pack = os.path.join(resources, "META-INF")
            os.makedirs(pack, exist_ok=True)
        else:
            mcmod = [
                {
                    "modid": "replaymodmcp",
                    "name": "ReplayMod MCP",
                    "description": "Client-side MCP bridge for ReplayMod camera paths.",
                    "version": addon_version,
                    "mcversion": mc,
                    "authorList": ["ReplayMod MCP"],
                    "dependants": ["replaymod"],
                }
            ]
            with open(os.path.join(resources, "mcmod.info"), "w", encoding="utf-8") as fh:
                json.dump(mcmod, fh, indent=2)
                fh.write("\n")
    else:
        fabric = {
            "schemaVersion": 1,
            "id": "replaymodmcp",
            "version": addon_version,
            "name": "ReplayMod MCP",
            "description": "Client-side MCP bridge for ReplayMod camera paths.",
            "authors": ["ReplayMod MCP"],
            "license": "MIT",
            "environment": "client",
            "entrypoints": {"client": ["com.replaymodmcp.fabric.ReplayModMcpFabric"]},
            "depends": {
                "fabricloader": ">=0.4.0",
                "minecraft": mc,
                "replaymod": "*",
            },
        }
        with open(os.path.join(resources, "fabric.mod.json"), "w", encoding="utf-8") as fh:
            json.dump(fabric, fh, indent=2)
            fh.write("\n")
    return resources, meta


def package(target):
    resources, meta = write_version_project(target)
    entry_dir, _ = ENTRY_CLASS[target["entrypoint"]]
    artifact = os.path.join(dist, meta["artifact"])
    with zipfile.ZipFile(artifact, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nImplementation-Title: ReplayMod MCP\nImplementation-Version: %s\nMinecraft-Version: %s\nModLoader: %s\n" % (addon_version, target["mc"], target["loader"]))
        add_tree(zf, os.path.join(build, "classes"))
        add_tree(zf, os.path.join(root, entry_dir))
        add_tree(zf, resources)
        zf.writestr("replaymodmcp-target.json", json.dumps(meta, indent=2) + "\n")
    return artifact


def main():
    os.makedirs(dist, exist_ok=True)
    artifacts = []
    for target in matrix["targets"]:
        artifacts.append(package(target))
    index = {
        "addonVersion": addon_version,
        "artifacts": [os.path.basename(path) for path in artifacts],
        "stdio": "replaymod-mcp-stdio.jar",
    }
    with open(os.path.join(dist, "index.json"), "w", encoding="utf-8") as fh:
        json.dump(index, fh, indent=2)
        fh.write("\n")
    print("packaged", len(artifacts), "version jars")


if __name__ == "__main__":
    main()
