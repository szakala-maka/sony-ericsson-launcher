"""Host checks for the original language assets. Run from any working directory."""
import base64
import json
from pathlib import Path
import subprocess
import tempfile


def main():
    tests = Path(__file__).resolve().parent
    root = tests.parents[2]
    main_dir = root / "android-launcher/native-shell/src/main"
    source = main_dir / "java/dev/k770/nativeui"
    assets = main_dir / "assets"
    originals = root / "artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs"
    links = json.loads((assets / "sony/linked/menu-links.json").read_text(encoding="utf-8"))
    with tempfile.TemporaryDirectory(dir=tests) as output:
        menu = Path(output) / "menu.tsv"
        with menu.open("w", encoding="utf-8") as file:
            for row in links["labels"]:
                english = base64.b64encode(row["english"].encode()).decode("ascii")
                print(row["symbol"], row["id"], english, sep="\t", file=file)
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", output, tests / "AssetManager.java", source / "OriginalLanguage.java",
                        source / "OriginalSymbolTable.java", source / "SonyLanguagePack.java",
                        tests / "LanguagePackTest.java"], check=True)
        subprocess.run(["java", "-cp", output, "dev.k770.nativeui.LanguagePackTest",
                        assets, originals, menu], check=True)


if __name__ == "__main__":
    main()
