"""Package only source files so local state and environments stay out of downloads."""

import json
import tomllib
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


def build() -> None:
    root = Path(__file__).resolve().parent
    manifest = json.loads((root / "manifest.json").read_text(encoding="utf-8"))
    project = tomllib.loads((root / "pyproject.toml").read_text(encoding="utf-8"))["project"]
    if manifest["version"] != project["version"]:
        raise ValueError("Update the bundle version to match pyproject.toml")
    output = root / "dist"
    output.mkdir(exist_ok=True)
    files = [root / name for name in ("manifest.json", "desktop.py", "pyproject.toml", "uv.lock", "README.md")]
    files.extend(sorted((root / "three_things").glob("*.py")))
    with ZipFile(output / "3-Things.mcpb", "w", compression=ZIP_DEFLATED) as desktop:
        for path in files:
            desktop.write(path, path.relative_to(root))
    with ZipFile(output / "3-Things-connector.zip", "w", compression=ZIP_DEFLATED) as source:
        for path in [*files, root / "bundle.py", *sorted((root / "tests").glob("test_*.py"))]:
            source.write(path, Path("connector") / path.relative_to(root))


if __name__ == "__main__":
    build()
