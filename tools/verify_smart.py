#!/usr/bin/env python3
"""Exercise an installed, already welcomed APK in a dedicated offline Android emulator."""
import argparse
import pathlib
import re
import shlex

from verify_apk import BUTTON, Device, PKG, app_id


def select(d, text):
    """The accessible result TextView is a child of a clickable card."""
    d.verify(text, app_id("smart_value"))
    parents = {child: node for node in d.tree.iter("node") for child in node}
    node = next(n for n in d.tree.iter("node") if n.get("text") == text and
                n.get("resource-id") == app_id("smart_value"))
    x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
    while node.get("clickable") != "true" and node in parents:
        node = parents[node]
    if node.get("clickable") != "true":
        raise AssertionError(f"No clickable card for {text!r}")
    d.shell("input", "tap", (x + right) // 2, (y + bottom) // 2)
    d.tree = None
    print("TAP result", text)


def send(d, query, action="SEND"):
    extra = "PROCESS_TEXT" if action == "PROCESS_TEXT" else "TEXT"
    status = d.shell("am", "start", "-W", "-f", "0x10008000", "-n", f"{PKG}/.ui.MainActivity",
                     "-a", "android.intent.action." + action, "-t", "text/plain", "--es",
                     "android.intent.extra." + extra, shlex.quote(query))
    if "Status: ok" not in status:
        raise RuntimeError(status)
    d.tree = None
    d.verify(query, app_id("smart_query"), "android.widget.EditText")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--out", required=True, type=pathlib.Path)
    parser.add_argument("--zh", action="store_true")
    parser.add_argument("--check-process-restore", action="store_true")
    args = parser.parse_args()
    d = Device(args.serial, args.out)
    if not re.fullmatch(r"emulator-\d+", args.serial) or d.shell("getprop", "ro.kernel.qemu") != "1":
        parser.error("Use a dedicated Android Emulator for this test.")
    print("Android API", d.shell("getprop", "ro.build.version.sdk"), d.shell("wm", "size"))
    d.start()
    d.verify("智能换算" if args.zh else "Smart", app_id("smart_convert"), BUTTON, True, "14-home")
    d.snapshot("15-examples")
    select(d, "5英尺8英寸是多少厘米" if args.zh else "5 ft 8 in to cm")
    d.verify("172.72 cm", app_id("smart_value"), capture="16-height")
    if args.check_process_restore:
        d.restore_process()
        d.verify("172.72 cm", app_id("smart_value"), capture="17-smart-restored")
    select(d, "172.72 cm")
    d.result("18-height-applied", "in", "68", "cm", "172.72")

    send(d, "一小时三十分钟换秒", action="PROCESS_TEXT")
    d.snapshot("19-duration")
    select(d, "5400 s")
    d.result("20-duration-applied", "min", "90", "s", "5400")

    send(d, "1975年1美元换港币")
    d.verify("46.872085964 HKD", app_id("smart_value"), capture="21-buying-power")
    send(d, "1975年1美元换港币 年均汇率")
    d.snapshot("22-annual")
    select(d, "4.93516666658 HKD")
    d.result("23-annual-applied", "USD (1975)", "1", "HKD", "4.93516666658")

    send(d, "10+5×2 kg to g")
    select(d, "20000 g")
    d.result("24-expression", "kg", "20", "g", "20000")
    d.verify("×", app_id("multiply_button"), BUTTON, True)
    d.verify("2", app_id("two_button"), BUTTON, True)
    d.result("25-continue", "kg", "20×2", "g", "40000")
    send(d, "1½ cups to mL")
    d.verify("354.88235475 mL", app_id("smart_value"), capture="26-fractions")
    send(d, "¥100 to USD")
    d.verify("CNY100 to USD", app_id("smart_value"), capture="27-ambiguous")
    d.verify("JPY100 to USD", app_id("smart_value"))
    print(f"PASS {d.checks} smart conversion accessibility checks")


if __name__ == "__main__":
    main()
