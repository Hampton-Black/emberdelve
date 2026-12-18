"""Launch the surroundings comparison with an isolated local server and no DM or TTS."""

import argparse
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time


TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parent.parent
SERVER = ROOT / "server"
LOGS = SERVER / "build/reports/m55-preview"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--generate", type=int, help="pin the site seed")
    parser.add_argument("--verify", action="store_true", help="check four site starts and exit")
    args = parser.parse_args()
    godot = os.getenv("GODOT") or shutil.which("godot") or "/Applications/Godot.app/Contents/MacOS/Godot"
    if not shutil.which(godot):
        parser.error("Set GODOT to the Godot executable or put godot on PATH.")

    env = os.environ.copy()
    env.pop("VENICE_API_KEY", None)
    env.pop("ELEVENLABS_API_KEY", None)
    jdk = Path(env.get("JAVA_25_HOME", "/opt/homebrew/opt/openjdk@25"))
    if jdk.exists():
        env["JAVA_HOME"] = str(jdk)
    subprocess.run(["./gradlew", "installDist"], cwd=SERVER, env=env, check=True)

    LOGS.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="ember-preview-") as temp:
        work = Path(temp)
        # Keep the server from loading the developer's local credentials.
        (work / ".env").touch()
        if not args.verify:
            sessions = SERVER / "sessions"
            sessions.mkdir(exist_ok=True)
            (work / "sessions").symlink_to(sessions, target_is_directory=True)
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        env["EMBERDELVE_SERVER"] = f"http://127.0.0.1:{port}"
        server = [SERVER / "build/install/emberdelve-server/bin/emberdelve-server", "--port", str(port)]
        if args.generate is not None:
            server.extend(["--generate", str(args.generate)])
        server_log = LOGS / "server.log"
        with server_log.open("w") as log:
            process = subprocess.Popen(server, cwd=work, env=env, stdout=log, stderr=log)
            try:
                for _ in range(160):
                    if process.poll() is not None:
                        raise RuntimeError(f"Server exited. See {server_log}")
                    if "dm=disabled" in server_log.read_text():
                        break
                    time.sleep(0.1)
                else:
                    raise RuntimeError(f"Server did not start with DM disabled. See {server_log}")
                preview_log = LOGS / "preview.log"
                client = [
                    godot, "--path", ROOT / "godot", "--windowed", "--resolution", "1440x900",
                    "--log-file", preview_log, "--script", TOOLS / "backdrops_gut_cmdln.gd",
                ]
                if args.verify:
                    client.extend(["--quit-after", "650", "--", "verify"])
                subprocess.run(client, env=env, check=True)
                if args.verify and "PASS site choice" not in preview_log.read_text():
                    raise RuntimeError(f"Backdrop verification failed. See {preview_log}")
            finally:
                if process.poll() is None:
                    process.terminate()
                    process.wait(timeout=10)


if __name__ == "__main__":
    main()
