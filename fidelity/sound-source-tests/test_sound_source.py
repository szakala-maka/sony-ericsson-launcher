"""Compile against SDK 35, then run isolated descriptor and policy checks on the host."""
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
SRC = HERE.parents[1] / "native-shell/src/main/java"
READER = SRC / "dev/k770/nativeui/files/SoundSource.java"


def main():
    sdk = os.getenv("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]
    jar = Path(sdk) / "platforms/android-35/android.jar"
    if not jar.is_file():
        raise FileNotFoundError(jar)
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror"]
    with tempfile.TemporaryDirectory(prefix="sound-source-") as build:
        api, host = Path(build) / "api", Path(build) / "host"
        subprocess.run([*javac, "-cp", jar, "-sourcepath", SRC, "-d", api, READER], check=True)
        print("PASS SoundSource and storage adapters compiled against Android API 35", flush=True)
        production = os.pathsep.join(map(str, (api, jar)))
        subprocess.run([*javac, "-cp", production, "-d", host, *sorted(HERE.rglob("*.java"))], check=True)
        subprocess.run(["java", "-cp", str(host) + os.pathsep + production,
                        "dev.k770.nativeui.files.SoundSourceTest"], check=True)


if __name__ == "__main__":
    main()
