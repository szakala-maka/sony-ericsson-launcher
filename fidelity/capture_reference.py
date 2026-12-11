"""Development-only original UI oracle. Never packaged or called by the Android app."""
from __future__ import annotations

import argparse
from contextlib import ExitStack
import hashlib
import json
from pathlib import Path
import socket
import sys
import time

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))
from k770.offline_runtime import offline_runtime
from k770.offline_session import OfflineSession
from k770.offline_startup import Startup, flight_home
from k770.dsp_backend import DspBackend
from k770.dsp_runtime import DSPController, crypto_wire_service
from k770.sim_runtime import SimController


def sha(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    output = args.output.resolve()
    parent = ROOT / "artifacts/android-launcher"
    if not output.is_relative_to(parent.resolve()) or output.exists():
        raise ValueError("Reference output must be a new child of this project's Android artifacts")
    output.mkdir(parents=True)
    flash = ROOT / "artifacts/k770-offline-home-v2-nor.bin"
    expected = "f2dde28050a555f39a501ea96c0c8dfc7a61e3d13cc847741a965825fb56e2e5"
    if sha(flash) != expected:
        raise ValueError("Original accepted reference image changed")
    executable = offline_runtime()
    report = dict(kind="development-original-ui-reference", android_runtime=False,
                  flash_sha256=expected, runtime_sha256=sha(executable), actions=[], captures=[])
    sequence = 0
    try:
        with ExitStack() as cleanup:
            backend = cleanup.enter_context(DspBackend())
            with socket.socket() as reservation:
                reservation.bind(("127.0.0.1", 0)); sim_port = reservation.getsockname()[1]
            session = cleanup.enter_context(OfflineSession.launch(executable, flash, paused=True,
                machine_options="gpio-in=2.6=0:4.1=1,ms=on,dma-pl080=on,dsp-transport=on,sha1-accelerator=on,sim-backend=host",
                dsp_backend_port=backend.port, sim_backend_port=sim_port))
            sim = cleanup.enter_context(SimController(sim_port))
            backend.wait_connected(timeout=10)
            dsp = DSPController(backend, crypto_wire_service).start(); cleanup.callback(dsp.close)

            def capture(label: str) -> bytes:
                nonlocal sequence
                if not label or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_" for c in label):
                    raise ValueError("Use a plain capture label")
                sequence += 1
                file = output / f"{sequence:04}-{label}.ppm"
                if file.exists():
                    raise FileExistsError(file)
                session.screendump(file)
                ppm = file.read_bytes()
                report["captures"].append(dict(path=file.name, sha256=hashlib.sha256(ppm).hexdigest()))
                return ppm

            def tap(key: str) -> None:
                session.key_press(key)
                try:
                    time.sleep(.12 if key == "ok" else .2)
                finally:
                    session.key_release(key)
                report["actions"].append(dict(type="physical-key", key=key))

            session.cont()
            observer = Startup(); started = time.monotonic(); frame = 0
            while time.monotonic() - started < 120:
                if dsp.error or sim.error:
                    raise RuntimeError(dsp.error or sim.error)
                frame += 1; temporary = output / "startup-current.ppm"
                session.screendump(temporary); ppm = temporary.read_bytes()
                for key in observer.advance(ppm, time.monotonic(), frame):
                    capture("startup-key-boundary"); tap(key)
                if observer.phase == "refused":
                    raise RuntimeError("Original Flight selection was not confirmed")
                if observer.phase == "home" and flight_home(ppm):
                    capture("flight-home"); break
                time.sleep(.5)
            else:
                capture("startup-incomplete")
                raise TimeoutError("Original reference startup did not reach verified Flight home")
            report["startup_events"] = observer.events
            print(json.dumps(dict(ready=True, pid=session.process.pid, output=str(output))), flush=True)
            print("Commands: capture NAME; tap KEY; press KEY; release KEY; wait SECONDS; quit", flush=True)
            for line in sys.stdin:
                command, _, value = line.strip().partition(" ")
                if command == "quit":
                    break
                if command == "capture":
                    capture(value); print(json.dumps(report["captures"][-1]), flush=True)
                elif command == "tap":
                    tap(value); print("key complete", flush=True)
                elif command in ("press", "release"):
                    getattr(session, "key_" + command)(value)
                    report["actions"].append(dict(type=command, key=value)); print("key edge complete", flush=True)
                elif command == "wait":
                    delay = float(value)
                    if not 0 <= delay <= 30:
                        raise ValueError("Reference wait exceeds thirty seconds")
                    time.sleep(delay); print("wait complete", flush=True)
                elif command:
                    raise ValueError("Unknown reference command")
            session.release_keys()
    finally:
        report["input_unchanged"] = sha(flash) == expected
        (output / "report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        if not report["input_unchanged"]:
            raise RuntimeError("Reference input unexpectedly changed")


if __name__ == "__main__":
    main()
