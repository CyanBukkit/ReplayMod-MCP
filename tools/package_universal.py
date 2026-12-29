#!/usr/bin/env python3
"""Package one universal addon jar, the same delivery shape as SharedShaderPacks."""
import json
import os
import sys
import zipfile

root, build, dist = sys.argv[1:4]
jar_name = "replaymod-mcp.jar"
out = os.path.join(dist, jar_name)

CLASS_DIRS = [
    os.path.join(build, "classes"),
    os.path.join(build, "forge1710"),
    os.path.join(build, "forge"),
    os.path.join(build, "fabric"),
]
RESOURCE_DIR = os.path.join(root, "universal", "src", "main", "resources")

FORBIDDEN_PREFIXES = (
    "cpw/",
    "net/minecraftforge/",
    "net/fabricmc/",
    "net/neoforged/",
)


def add_tree(zf, folder, skip_prefixes=()):
    for dirpath, _, filenames in os.walk(folder):
        for name in filenames:
            path = os.path.join(dirpath, name)
            rel = os.path.relpath(path, folder).replace(os.sep, "/")
            if any(rel.startswith(prefix) for prefix in skip_prefixes):
                continue
            zf.write(path, rel)


os.makedirs(dist, exist_ok=True)
if os.path.exists(out):
    os.remove(out)

with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_DEFLATED) as zf:
    for folder in CLASS_DIRS:
        add_tree(zf, folder, FORBIDDEN_PREFIXES)
    add_tree(zf, RESOURCE_DIR)
    manifest = (
        "Manifest-Version: 1.0\n"
        "Implementation-Title: ReplayMod MCP\n"
        "Implementation-Version: 1.2.0\n"
        "Implementation-Vendor: CyanBukkit\n"
    )
    zf.writestr("META-INF/MANIFEST.MF", manifest)

matrix = json.load(open(os.path.join(root, "versions", "matrix.json"), encoding="utf-8"))
index = {
    "addon": "replaymod-mcp",
    "version": matrix.get("addonVersion", "1.2.0"),
    "jar": jar_name,
    "stdio": "replaymod-mcp-stdio.jar",
    "targets": matrix["targets"],
    "notPublic": matrix.get("notPublic", []),
}
with open(os.path.join(dist, "index.json"), "w", encoding="utf-8") as handle:
    json.dump(index, handle, indent=2, ensure_ascii=False)
    handle.write("\n")

print("packaged", out)
