"""Compile RadioChannels for Java 8 against API 35, then run that bytecode on the host."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    media = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/media"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production,
                        media / "RadioChannels.java"], check=True)
        print("PASS RadioChannels against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", production, "-d", host,
                        here / "host/SharedPreferences.java", here / "RadioChannelsTest.java"],
                       check=True)
        subprocess.run(["java", "-ea", "-cp", os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.media.RadioChannelsTest"], check=True)


if __name__ == "__main__":
    main()
