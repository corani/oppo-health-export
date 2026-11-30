#!/usr/bin/env python3
"""Start an on-phone collection over ADB and print its result. Standard library only."""
import argparse
import datetime as dt
import json
import os
import subprocess
import sys
import time
import uuid

PACKAGE = "dev.daniel.healthexport"


def main():
    today = dt.date.today()
    end = today - dt.timedelta(days=today.weekday() + 1)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--start", default=str(end - dt.timedelta(days=6)), type=dt.date.fromisoformat)
    parser.add_argument("--end", default=str(end), type=dt.date.fromisoformat)
    parser.add_argument("--adb", default=os.environ.get("ADB", "adb"))
    parser.add_argument("--serial")
    parser.add_argument("--format", choices=("json", "markdown"), default="json")
    parser.add_argument("--timeout", type=int, default=1800)
    args = parser.parse_args()
    if args.start > args.end or args.end > today:
        parser.error("Choose an ordered range ending today or earlier.")
    adb = [args.adb] + (["-s", args.serial] if args.serial else [])
    request = "agent-" + uuid.uuid4().hex[:16]

    def run(*command):
        return subprocess.run(adb + list(command), check=True, capture_output=True, text=True, encoding="utf-8", timeout=30).stdout

    def read(kind):
        return run("shell", "content", "read", "--uri", f"content://{PACKAGE}.results/jobs/{request}/{kind}")

    response = run("shell", "am", "broadcast", "-n", PACKAGE + "/.ControlReceiver", "-a", PACKAGE + ".COLLECT",
                   "--es", "start", str(args.start), "--es", "end", str(args.end), "--es", "request_id", request)
    if "result=0" not in response:
        raise RuntimeError(response.strip())
    print(f"Request {request}", file=sys.stderr)
    previous = ""
    deadline = time.monotonic() + args.timeout
    try:
        while True:
            status = json.loads(read("status"))
            message = status["message"]
            if message != previous:
                print(message, file=sys.stderr)
                previous = message
            if status["state"] != "running":
                print(read("result" if args.format == "json" else "markdown"), end="")
                return 0 if status["state"] == "complete" else 1
            if time.monotonic() >= deadline:
                raise TimeoutError("Collection timed out; cancellation requested. Partial results remain on the phone.")
            time.sleep(2)
    except (KeyboardInterrupt, TimeoutError):
        run("shell", "am", "broadcast", "-n", PACKAGE + "/.ControlReceiver", "-a", PACKAGE + ".CANCEL")
        raise


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, RuntimeError, subprocess.SubprocessError) as error:
        print(error, file=sys.stderr)
        sys.exit(1)
