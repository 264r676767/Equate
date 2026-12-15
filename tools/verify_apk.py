#!/usr/bin/env python3
"""Black-box smoke test of an installed, freshly launched Equate APK on an offline test AVD.

Uses only the Android platform accessibility tree, even for a non-debuggable R8 build.
Install the app yourself on the disposable emulator first. This script never clears app data.
"""
import argparse
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "com.llamacorp.equate"
TEXT = "android.widget.TextView"
BUTTON = "android.widget.Button"
LIST_ID = "android:id/text1"


def app_id(name):
    return f"{PKG}:id/{name}"


class Device:
    def __init__(self, serial, output):
        self.serial = serial
        self.output = output
        self.output.mkdir(parents=True, exist_ok=True)
        self.tree = None
        self.xml = None
        self.checks = 0

    def adb(self, *args, check=True):
        result = subprocess.run(["adb", "-s", self.serial, *map(str, args)], timeout=25,
                                capture_output=True, check=check)
        return result.stdout

    def shell(self, *args, check=True):
        return self.adb("shell", *args, check=check).decode().strip()

    def start(self):
        result = self.shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
                            "-c", "android.intent.category.LAUNCHER", "-f", "0x10200000",
                            "-n", f"{PKG}/.ui.MainActivity")
        if "Status: ok" not in result:
            raise RuntimeError(result)
        self.tree = None

    def dump(self):
        remote = "/data/local/tmp/equate-verify.xml"
        result = self.shell("uiautomator", "dump", "--compressed", remote)
        if "dumped" not in result.lower():
            raise RuntimeError("UIAutomator could not capture the foreground window: " + result)
        self.xml = self.adb("exec-out", "cat", remote)
        self.tree = ET.fromstring(self.xml)

    def snapshot(self, name):
        if self.tree is None:
            self.dump()
        (self.output / f"{name}.xml").write_bytes(self.xml)
        (self.output / f"{name}.png").write_bytes(self.adb("exec-out", "screencap", "-p"))

    def verify(self, text, resource, widget=TEXT, tap=False, capture=None):
        for _ in range(3):
            if self.tree is None:
                self.dump()
            for element in self.tree.iter("node"):
                a = element.attrib
                if (a["package"] != PKG or a["class"] != widget or a["text"] != text
                        or (resource is not None and a["resource-id"] != resource)
                        or a["enabled"] != "true" or (tap and a["clickable"] != "true")):
                    continue
                x, y, right, bottom = map(int, re.findall(r"-?\d+", a["bounds"]))
                if right <= x or bottom <= y:
                    continue
                if capture:
                    self.snapshot(capture)
                print("TAP" if tap else "PASS", widget, a["resource-id"] or "(label)", repr(text))
                if tap:
                    self.shell("input", "tap", (x + right) // 2, (y + bottom) // 2)
                    self.tree = None
                self.checks += 1
                return
            self.tree = None
        self.snapshot("unexpected")
        raise AssertionError(f"Missing {widget} / {resource} / {text!r}")

    def unit(self, index, caption):
        self.verify(caption, app_id(f"convert_button{index}"), BUTTON, True)

    def result(self, name, source, value, target, converted):
        for key, expected in [("source_unit", source), ("input_value", value),
                              ("target_unit", target), ("result_value", converted)]:
            self.verify(expected, app_id(key))
        self.snapshot(name)

    def restore_process(self):
        previous = self.shell("pidof", "-s", PKG)
        if not previous.isdigit():
            raise AssertionError("No foreground application process")
        self.shell("input", "keyevent", "KEYCODE_HOME")
        # Wait until the launcher has taken focus and the activity has saved its state.
        for _ in range(6):
            self.dump()
            if not any(node.get("package") == PKG for node in self.tree.iter("node")):
                break
        else:
            raise AssertionError("Equate never entered the background")
        user = self.shell("am", "get-current-user")
        if not user.isdigit():
            raise RuntimeError("Cannot establish emulator user")
        for _ in range(12):
            # The first call may be ignored while the process still has foreground priority.
            self.shell("am", "kill", "--user", user, PKG)
            time.sleep(0.5)
            if previous != self.shell("pidof", "-s", PKG, check=False):
                break
        else:
            raise AssertionError("Android did not reclaim the background process")
        self.start()
        current = self.shell("pidof", "-s", PKG)
        if previous == current or not current.isdigit():
            raise AssertionError("A new application process could not be verified")
        print("PASS process restarted", previous, "->", current)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="dedicated emulator, e.g. emulator-5554")
    parser.add_argument("--out", required=True, type=pathlib.Path)
    parser.add_argument("--check-process-restore", action="store_true",
                        help="send the app home, terminate only its background process, reopen the task")
    args = parser.parse_args()
    d = Device(args.serial, args.out)
    if not re.fullmatch(r"emulator-\d+", args.serial) or d.shell("getprop", "ro.kernel.qemu") != "1":
        parser.error("Use a dedicated Android Emulator for this test.")
    print("Android API", d.shell("getprop", "ro.build.version.sdk"), d.shell("wm", "size"))
    d.start()
    d.verify("OK", "android:id/button1", BUTTON, True, "01-welcome")
    d.verify("Currency", None, tap=True)
    d.unit(6, "USD/[1975]")
    d.verify("1975", LIST_ID, tap=True, capture="02-years")
    d.unit(9, "➜ HKD")
    d.result("03-usd-hkd", "USD (1975)", "1", "HKD", "46.872085964")
    d.unit(1, "USD")
    d.unit(1, "USD")
    d.unit(3, "➜ CAD")
    d.result("04-usd-cad", "USD (1975)", "1", "CAD", "8.5856481045")
    d.verify("Area", None, tap=True)
    d.unit(1, "IN²")
    d.verify("1", app_id("one_button"), BUTTON, True)
    d.verify("0", app_id("zero_button"), BUTTON, True)
    d.unit(4, "➜ ACRE")
    d.result("05-acres", "IN²", "10", "ACRE", "1.59422507907e-6")
    d.verify("Length", None, tap=True)
    d.unit(10, "MORE…")
    d.verify("Nanometers", LIST_ID, tap=True, capture="06-length-list")
    d.result("07-nanometers", "nm", "1", "m", "1e-9")
    d.verify("Weight", None, tap=True)
    d.unit(10, "MORE…")
    d.verify("Grains", LIST_ID, tap=True, capture="08-weight-list")
    d.result("09-grains", "gr", "1", "kg", "6.479891e-5")
    if args.check_process_restore:
        d.verify("Area", None, tap=True)
        for button, label in [("plus", "+"), ("five", "5"), ("multiply", "×"), ("two", "2")]:
            d.verify(label, app_id(f"{button}_button"), BUTTON, True)
        d.verify("= 20", app_id("calculated"))
        d.result("10-expression", "IN²", "10+5×2", "ACRE", "3.18845015815e-6")
        d.restore_process()
        d.result("11-restored", "IN²", "10+5×2", "ACRE", "3.18845015815e-6")
        d.verify("Currency", None, tap=True)
        d.result("12-restored-usd", "USD (1975)", "1", "CAD", "8.5856481045")
        d.verify("Weight", None, tap=True)
        d.result("13-restored-unit", "gr", "1", "kg", "6.479891e-5")
    print(f"PASS {d.checks} native accessibility checks")


if __name__ == "__main__":
    main()
