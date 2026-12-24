#!/usr/bin/env python3
"""Package the APatch / KernelSU / Magisk MiSans VF module into a flashable ZIP."""

from __future__ import annotations

import pathlib
import sys
import zipfile

EXEC_NAMES = {
    "customize.sh",
    "post-fs-data.sh",
    "patch_fonts.sh",
    "uninstall.sh",
    "update-binary",
}


def read_module_version(module_dir: pathlib.Path) -> str:
    prop = module_dir / "module.prop"
    for line in prop.read_text(encoding="utf-8").splitlines():
        if line.startswith("version="):
            return line.split("=", 1)[1].strip()
    return "unknown"


def build(out_path: pathlib.Path | None = None) -> pathlib.Path:
    repo_root = pathlib.Path(__file__).resolve().parent.parent
    module_dir = repo_root / "module"
    version = read_module_version(module_dir)

    if out_path is None:
        dist_dir = repo_root / "dist"
        dist_dir.mkdir(parents=True, exist_ok=True)
        out_path = dist_dir / f"MiSans-LOS24-APatch-{version}.zip"
    else:
        out_path.parent.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(
        out_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6
    ) as zf:
        for p in sorted(module_dir.rglob("*")):
            if p.is_dir():
                continue
            rel = p.relative_to(module_dir).as_posix()
            data = p.read_bytes()
            if not p.name.endswith(".ttf"):
                data = data.replace(b"\r\n", b"\n")
            zi = zipfile.ZipInfo(rel)
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.create_system = 3  # Unix
            mode = 0o100755 if p.name in EXEC_NAMES else 0o100644
            zi.external_attr = mode << 16
            zf.writestr(zi, data)

    with zipfile.ZipFile(out_path, "r") as zf:
        bad = zf.testzip()
        if bad is not None:
            raise RuntimeError(f"Corrupt ZIP entry: {bad}")

    print(f"Built {out_path} ({out_path.stat().st_size:,} bytes)")
    return out_path


if __name__ == "__main__":
    target = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else None
    build(target)
