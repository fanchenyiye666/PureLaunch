"""Opt-in smoke check for a dedicated emulator with both sample and PureLaunch installed."""
import argparse
import subprocess
import time


parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--adb", default="adb")
parser.add_argument("--runs", type=int, default=3)
args = parser.parse_args()
if not args.serial.startswith(("emulator-", "127.0.0.1:")):
    parser.error("Use an isolated emulator, not a personal phone.")

def shell(*argv):
    return subprocess.check_output([args.adb,"-s",args.serial,"shell",*argv],timeout=20).decode(errors="replace")

def test(options, expected, delay):
    shell("am","start","-W","-n","cn.purelaunch/.MainActivity")
    time.sleep(.6)
    shell("am","start","-S","-W","-n","cn.purelaunch.sample/.Demo",*options)
    time.sleep(delay)
    state = shell("run-as","cn.purelaunch.sample","cat","files/state").strip()
    print(expected, state, flush=True)
    if state != expected:
        raise SystemExit("Unexpected state. Check the sample, whitelist and accessibility status.")

for _ in range(args.runs):
    test([], "clicked-3", 3.3)
test(["--ez","guide","true"], "guide", 3)
test(["--ei","layers","5"], "show-5", 4.5)
test(["--es","scenario","nested"], "clicked-nested", 2)
test(["--es","scenario","ambiguous"], "show-ambiguous", 2)
test(["--es","scenario","touch"], "clicked-touch", 2)
shell("am","start","-W","-n","cn.purelaunch/.MainActivity")
