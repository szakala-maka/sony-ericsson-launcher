"""Check the API 35 build and exercise SongIndex with synthetic fingerprints on the host."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    media = src / "dev/k770/nativeui/media"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        codec = media / "SongPrint.java"
        stub = here / "host/SongPrint.java"
        subprocess.run([*compiler, "-cp", android, "-sourcepath", src, "-d", production,
                        media / "SongIndex.java", codec], check=True)
        print("PASS SongIndex against Android API 35 with SongPrint", flush=True)
        subprocess.run([*compiler, "-cp", os.pathsep.join(map(str, (production, android))),
                        "-d", host, here.parent / "my-card-store-tests/host/Context.java",
                        here.parent / "accept-store-tests/host/AtomicFile.java",
                        here / "SongIndexTest.java", here / "SongIndexCodecTest.java"], check=True)
        java = ["java", "-ea", "-Xmx64m", "-cp"]
        classpath = os.pathsep.join(map(str, (host, production)))
        subprocess.run([*java, classpath, "dev.k770.nativeui.media.SongIndexCodecTest", work], check=True)
        subprocess.run([*compiler, "-d", host, stub], check=True)
        subprocess.run([*java, classpath, "dev.k770.nativeui.media.SongIndexTest", work], check=True)


if __name__ == "__main__":
    main()
