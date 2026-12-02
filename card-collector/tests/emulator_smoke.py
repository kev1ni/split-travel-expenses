"""Verify that other apps and SMS are ignored even with an old app selection."""

import argparse
import base64
import re
import shlex
import sqlite3
import subprocess
import tempfile
import time
from contextlib import closing
from pathlib import Path


PACKAGE = "kr.trip.collector"
ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / "android/app/build/outputs/apk/debug/app-debug.apk"
MESSAGE = "approved JPY 3200 merchant: SORA MART approval ref: 00123456"


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--device", required=True, help="Disposable emulator, such as emulator-5554")
    cli.add_argument("--adb", default="adb")
    cli.add_argument("--apk", type=Path, default=APK, help="Debuggable collector APK to install")
    args = cli.parse_args()
    if not re.fullmatch(r"emulator-[0-9]+", args.device):
        cli.error("Use a disposable Android emulator")

    def adb(*command, check=True):
        return subprocess.run([args.adb, "-s", args.device, *command], capture_output=True,
                              timeout=60, check=check)

    def shell(*command):
        return adb("shell", shlex.join(command)).stdout.decode().strip()

    if shell("getprop", "ro.boot.qemu") != "1" or shell("getprop", "sys.boot_completed") != "1":
        cli.error("Start the test emulator and wait for Android to finish booting")
    if shell("pm", "list", "packages", PACKAGE).strip():
        cli.error("Use a clean emulator without a previous collector installation")
    adb("install", str(args.apk))
    package_info = shell("dumpsys", "package", PACKAGE)
    assert all(permission not in package_info for permission in
               ("android.permission.RECEIVE_SMS", "android.permission.READ_SMS")), "Unexpected SMS permission"
    # Legacy selection persisted by older APKs.
    prefs = ('<map><boolean name="enabled" value="true"/>'
             '<string name="issuer">Demo</string><string name="sms_senders">15881234</string>'
             '<string name="card_package">com.android.shell</string></map>')
    encoded = base64.b64encode(prefs.encode()).decode()
    shell("run-as", PACKAGE, "mkdir", "-p", "shared_prefs")
    shell("run-as", PACKAGE, "sh", "-c", f"echo {encoded} | base64 -d > shared_prefs/collector.xml")
    print(shell("am", "start", "-W", "-n", PACKAGE + "/.MainActivity"), flush=True)
    shell("cmd", "notification", "allow_listener", PACKAGE + "/.CardNotificationListener")
    time.sleep(2)

    def sms(number, message):
        response = adb("emu", "sms", "send", number, message).stdout
        if b"OK" not in response:
            raise RuntimeError("Emulator console rejected the SMS fixture")

    try:
        # Even a sender previously allowed on v0.3 must not create an event.
        sms_ref = str(time.time_ns())[-8:]
        sms("15881234", f"approved JPY 7777 merchant: SORA MART approval ref: {sms_ref}")
        shell("cmd", "notification", "post", "-t", "Demo", "travel-fixture", MESSAGE)
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            inbox = shell("content", "query", "--uri", "content://sms/inbox", "--projection", "_id",
                          "--where", f"address='15881234' AND body LIKE '%{sms_ref}%'")
            if "Row: " in inbox:
                break
            time.sleep(2)
        else:
            raise RuntimeError("Test SMS did not reach the emulator's messaging inbox")
        time.sleep(5)
        with tempfile.TemporaryDirectory() as folder:
            snapshot = Path(folder) / "events.db"
            for suffix in ("", "-wal"):
                result = adb("exec-out", "run-as", PACKAGE, "cat",
                             "databases/card-outbox.db" + suffix, check=False)
                header = result.stdout[:4]
                valid = header == b"SQLi" if not suffix else header.hex() in ("377f0682", "377f0683")
                if result.returncode == 0 and valid:
                    Path(str(snapshot) + suffix).write_bytes(result.stdout)
            if snapshot.exists():
                with closing(sqlite3.connect(snapshot)) as db:
                    assert db.execute("SELECT count(*) FROM events").fetchone() == (0,)
        print("PASS: ignored SMS and a push from the previously selected app.")
    finally:
        shell("cmd", "notification", "disallow_listener", PACKAGE + "/.CardNotificationListener")


if __name__ == "__main__":
    main()
