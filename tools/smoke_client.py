"""Launch the real Fabric client on the CI virtual display and check initial rendering."""
from pathlib import Path
import os
import signal
import shutil
import subprocess
import time

log = Path("client-smoke.log")
with log.open("w", encoding="utf-8") as out:
    process = subprocess.Popen(
        ["gradle", "runClient", "--no-daemon"],
        stdout=out, stderr=subprocess.STDOUT, start_new_session=True,
        env={**os.environ, "LIBGL_ALWAYS_SOFTWARE": "1", "ALSOFT_DRIVERS": "null"},
    )
    start = time.monotonic()
    ready = None
    try:
        while time.monotonic() - start < 180:
            text = log.read_text(encoding="utf-8", errors="replace")
            if process.poll() is not None:
                raise RuntimeError("Minecraft client terminated before the smoke check")
            if "Mixin apply failed" in text or "Crash report saved to" in text:
                raise RuntimeError("Minecraft client reported a crash")
            # A CI runner may have no playback device. GUI readiness does not depend on audio.
            window = True
            if shutil.which("xwininfo"):
                window = "Minecraft" in subprocess.run(["xwininfo", "-root", "-tree"], capture_output=True, text=True).stdout
            if "gui.png-atlas" in text and window:
                ready = ready or time.monotonic()
                if time.monotonic() - ready >= 10:
                    print("Minecraft client resources and initial screen rendered without a crash.")
                    break
            time.sleep(2)
        else:
            raise RuntimeError("Minecraft client did not reach the initial screen within 180 seconds")
    finally:
        if process.poll() is None:
            os.killpg(process.pid, signal.SIGTERM)
            try:
                process.wait(timeout=12)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
                process.wait()
        print(log.read_text(encoding="utf-8", errors="replace")[-24000:])
