#!/usr/bin/env python3
"""Black-box tests for the signed Equate package on disposable Android emulators.

Run 'languages' or run 'online' followed by 'cached' on the same AVD.
The online test explicitly opts the test AVD into Country.is and then switches
to manual English. Only a SHA-256 fingerprint, never the IP or a prices file,
is used to compare a market result after restarting offline.
"""
import argparse
import hashlib
import os
import pathlib
import re
import time
from datetime import datetime

from verify_apk import Device, PKG, app_id

LANGUAGES = [
    ("简体中文", "设置", "行情", "zh"),
    ("繁體中文", "設定", "行情", "hant"),
    ("日本語", "設定", "相場", "ja"),
    ("한국어", "설정", "환율", "ko"),
    ("Español", "Ajustes", "Mercado", "es"),
    ("Français", "Paramètres", "Cours", "fr"),
    ("Deutsch", "Einstellungen", "Kurse", "de"),
    ("Português", "Configurações", "Câmbio", "pt"),
    ("English", "Settings", "Market", "en"),
]


class RegionDevice(Device):
    @staticmethod
    def bounds(node):
        return list(map(int, re.findall(r"-?\d+", node.get("bounds"))))

    def find(self, key, label=None):
        if self.tree is None:
            self.dump()
        if key and ":" not in key:
            key = app_id(key)
        return next((n for n in self.tree.iter("node") if n.get("package") == PKG and
                     (not key or n.get("resource-id") == key) and
                     (label is None or n.get("text") == label)), None)

    def need(self, key, label=None, scroll=False):
        for _ in range(5):
            n = self.find(key, label)
            if n is not None:
                x, y, r, b = self.bounds(n)
                if b > y and r > x and (not scroll or b - y >= 40):
                    return n
            if scroll:
                view = next((v for v in self.tree.iter("node") if v.get("scrollable") == "true"
                             and v.get("package") == PKG), None)
                if view is not None:
                    x, y, r, b = self.bounds(view)
                    self.shell("input", "swipe", (x+r)//2, b-(b-y)//6, (x+r)//2, y+(b-y)//6, 330)
            self.tree = None
        raise AssertionError(f"Missing visible control {key} {label or ''}")

    def hit(self, key, label=None, scroll=False):
        node = self.need(key, label, scroll)
        assert node.get("enabled") == "true", key
        x, y, r, b = self.bounds(node)
        self.shell("input", "tap", (x+r)//2, (y+b)//2)
        self.tree = None
        time.sleep(.35)

    def text(self, key):
        return self.need(key).get("text")

    def launch(self):
        self.shell("am", "force-stop", PKG)
        self.start()
        if self.find("android:id/button1", "OK") is not None:
            self.hit("android:id/button1", "OK")
        self.need("settings")

    def languages(self):
        for name, title, button, tag in LANGUAGES:
            self.hit("settings")
            self.hit("language_button", scroll=True)
            if tag == "zh":
                self.snapshot("language-picker")
            self.hit("android:id/text1", name, scroll=True)
            self.need(None, title)
            assert name in self.text("language_button"), tag
            self.hit("android:id/button1")
            self.need("market_button", button)
            for label in ["Currency", "Area", "Length", "Weight"]:
                n = self.need(None, label)
                assert n.get("class") == "android.widget.TextView" and n.get("clickable") == "true"
            for index, label in [(1, "USD"), (3, "➜ CAD"), (6, "USD/[1975]"), (9, "➜ HKD"), (10, "MORE…")]:
                assert self.text(f"convert_button{index}") == label
            self.snapshot("home-" + tag)
            print("PASS", name, "localized settings, market, four legacy tabs and five shortcuts")
            if tag == "zh":
                self.hit("detail_action")
                self.need("daily", "每日参考价")
                self.snapshot("daily-zh")
                self.hit("android:id/button2")
                self.hit(None, "Length")
                self.hit("convert_button10")
                self.need("android:id/text1", "Nanometers")
                self.need("localized_unit", "纳米")
                self.snapshot("units-zh")
                self.hit("android:id/text1", "Nanometers")
                assert self.text("source_unit") == "nm"
                self.hit(None, "Currency")
        self.launch()
        self.need("market_button", "Market")
        self.hit("settings")
        self.hit("language_button", scroll=True)
        self.hit("language_system")
        self.hit("android:id/button1")
        print("PASS nine languages, persistence after restart, localized MORE… and return to system")

    def ip(self):
        self.hit("settings")
        self.hit("language_button", scroll=True)
        self.hit("language_auto")
        assert "Country.is" in self.text("android:id/message")
        self.hit("android:id/button1")
        for _ in range(8):
            status = self.text("region_status")
            if re.search(r"[(（][A-Z]{2}[)）]", status):
                break
            self.tree = None
        else:
            raise AssertionError("No detected ISO region")
        assert not re.search(r"\d+\.\d+\.\d+\.\d+", status)
        self.need("language_retry")
        print("PASS IP consent, valid network region, no IP in the UI")
        self.hit("android:id/text1", "English", scroll=True)
        self.need(None, "Settings")
        self.hit("android:id/button1")
        self.launch()
        self.need("market_button", "Market")
        print("PASS manual language restored after process restart")

    def check_time(self):
        return datetime.strptime(self.text("market_checked").split(" · ")[-1], "%Y-%m-%d %H:%M:%S")

    def wait_update(self, before=None, timeout=32):
        deadline = time.monotonic() + timeout
        while time.monotonic() <= deadline:
            self.tree = None
            if self.text("market_status") not in ("Updating rates…", "Loading rates…"):
                try:
                    when = self.check_time()
                    if before is None or when > before:
                        return when
                except ValueError:
                    pass
            if timeout > 60:
                time.sleep(12)
        raise AssertionError("No newer successful check")

    def fingerprint(self):
        self.need("market_attribution", "Rates by Exchangerate.dev")
        assert self.need("market_attribution").get("clickable") == "true"
        amount = self.text("market_result")
        assert re.fullmatch(r"\d+(?:\.\d+)? EUR", amount), "No EUR result"
        as_of = self.text("market_as_of")
        assert "min delay" in as_of and "Quoted" in as_of
        return hashlib.sha256((amount + "|" + as_of + "|" + self.text("market_checked")).encode()).hexdigest()

    def online(self, watch):
        self.ip()
        self.hit("market_button")
        first = self.wait_update()
        self.fingerprint()
        print("PASS clickable attribution, independent quote timestamp and declared delay")
        self.hit("market_swap")
        assert self.text("market_base") == "EUR" and self.text("market_target") == "USD"
        self.hit("market_swap")
        self.hit("daily")
        self.need("market_attribution", "European Central Bank · Reference rates")
        first_daily = self.wait_update()
        assert "ECB" in self.text("market_as_of")
        self.hit("android:id/button1")
        daily = self.wait_update(first_daily)
        print("PASS daily ECB manual refresh", first_daily.isoformat(), "→", daily.isoformat())
        self.hit("intraday")
        self.hit("android:id/button1")
        latest = self.wait_update(first)
        print("PASS intraday manual refresh", first.isoformat(), "→", latest.isoformat())
        if watch:
            after = self.wait_update(latest, 385)
            print("PASS foreground automatic update", latest.isoformat(), "→", after.isoformat())
        (self.output / "check.sha256").write_text(self.fingerprint())

    def cached(self):
        self.need("market_button", "Market")
        self.hit("market_button")
        assert self.text("market_status").startswith("Offline")
        assert self.fingerprint() == (self.output / "check.sha256").read_text()
        print("PASS identical market conversion, quote date and check time on offline cold launch")
        self.hit("daily")
        assert self.text("market_status").startswith("Offline")
        self.check_time()
        assert "ECB" in self.text("market_as_of")
        print("PASS offline ECB cache with its own successful-check timestamp")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--serial", required=True)
    p.add_argument("--out", type=pathlib.Path, required=True)
    p.add_argument("--watch", action="store_true")
    p.add_argument("case", choices=["languages", "online", "cached"])
    args = p.parse_args()
    dev = RegionDevice(args.serial, args.out)
    if not re.fullmatch(r"emulator-\d+", dev.serial) or dev.shell("getprop", "ro.kernel.qemu") != "1":
        p.error("Dedicated emulator required")
    print("Android API", dev.shell("getprop", "ro.build.version.sdk"), args.case)
    dev.launch()
    if args.case == "languages":
        dev.languages()
    elif args.case == "online":
        dev.online(args.watch)
    else:
        dev.cached()
