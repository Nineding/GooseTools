"""Bundle only the tested client jars from a local staging directory."""
from hashlib import sha256
from pathlib import Path
import argparse
import json
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.search(r"^mod_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M)[1].strip()
DEPENDENCIES = {
    "fabric-api": "0.170.1+26.4.1",
    "xaerominimap": "26.6.4",
    "xaeroworldmap": "1.47.5",
    "jei": "32.5.0.18",
    "mezz_config": "0.7.6",
    "jade": "26.4.3+fabric",
    "cloth-config": "26.4.173",
    "voicechat": "2.6.28+26.4.1",
    "sound_physics_remastered": "1.5.5+26.4.1",
}


def build(directory):
    runtime = ROOT / "build/libs" / f"goosetools-{VERSION}.jar"
    with zipfile.ZipFile(runtime) as jar:
        meta = json.loads(jar.read("fabric.mod.json"))
        if (meta["id"], meta["version"]) != ("goosetools", VERSION):
            raise ValueError("Unexpected GooseTools build")
        jar.getinfo("goosemanhunt-catalog.tsv")
        jar.getinfo("network/goose/manhunt/catalog/Catalog.class")
        jar.getinfo("network/goose/manhunt/catalog/Veteran.class")
        mixins = json.loads(jar.read("goosetools.catalog.mixins.json"))["client"]
        for name in ("VeteranFovMixin", "VeteranUseMixin", "VeteranPlayerMixin", "VeteranFluidMixin",
                     "PunchyConfigMixin", "PunchyMovesMixin", "PunchyCameraMixin",
                     "PunchyCameraSettingsMixin", "PunchySpatialMixin", "PunchyEmoteMixin",
                     "PunchyExpressionsMixin", "PunchyRenderMixin"):
            if name not in mixins:
                raise ValueError(f"Missing client hook {name}")
            jar.getinfo(f"network/goose/manhunt/catalog/mixin/{name}.class")

    files = {"goosetools": runtime}
    for path in sorted(directory.glob("*.jar")):
        with zipfile.ZipFile(path) as jar:
            if "fabric.mod.json" not in jar.namelist():
                continue
            meta = json.loads(jar.read("fabric.mod.json"))
        key = meta["id"]
        if key not in DEPENDENCIES or meta["version"] != DEPENDENCIES[key]:
            continue
        if key in files:
            raise ValueError(f"Duplicate {key} in {directory}")
        files[key] = path
    missing = DEPENDENCIES.keys() - files.keys()
    if missing:
        raise ValueError(f"Missing tested versions of {sorted(missing)}")

    dest = ROOT / "build/distributions" / f"GooseTools-Unified-{VERSION}-Fabric-26.4.1.zip"
    dest.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(dest, "w", compression=zipfile.ZIP_DEFLATED) as out:
        sums = []
        for path in files.values():
            name = f"mods/{path.name}"
            data = path.read_bytes()
            sums.append(f"{sha256(data).hexdigest()}  {name}\n")
            out.writestr(name, data)
        out.writestr("SHA256SUMS.txt", "".join(sums))
        out.write(ROOT / "docs/unified-client.md", "安装与切服说明.md")
    with zipfile.ZipFile(dest) as archive:
        if bad := archive.testzip():
            raise ValueError(f"Damaged entry {bad}")
    print(dest, sha256(dest.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="Folder containing the nine Fabric dependencies")
    build(parser.parse_args().directory)
