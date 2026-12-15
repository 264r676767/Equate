#!/usr/bin/env python3
"""Verify captured Android UI hierarchies and index exact nodes for the offline inspector."""
import json
import re
import struct
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "reports"
PKG = "com.llamacorp.equate"
TEXT = "android.widget.TextView"
BUTTON = "android.widget.Button"


def text(name, label):
    return (f"{PKG}:id/{name}", TEXT, label, False)


def button(number, label):
    return (f"{PKG}:id/convert_button{number}", BUTTON, label, True)


def field_set(tab, src, target, result, value="1"):
    return [("", TEXT, tab, True), text("source_unit", src), text("input_value", value),
            text("target_unit", target), text("result_value", result)]


def item(label):
    return "android:id/text1", TEXT, label, True


SCENES = {
    "01-welcome": [("android:id/button1", BUTTON, "OK", True)],
    "02-years": [item("1975")],
    "03-usd-hkd": field_set("Currency", "USD (1975)", "HKD", "46.872085964") +
                  [button(6, "USD/[1975]"), button(9, "➜ HKD"), button(1, "USD"), button(3, "➜ CAD")],
    "04-usd-cad": field_set("Currency", "USD (1975)", "CAD", "8.5856481045") +
                  [button(1, "USD"), button(3, "➜ CAD")],
    "05-acres": field_set("Area", "IN²", "ACRE", "1.59422507907e-6", "10") +
                [button(1, "IN²"), (f"{PKG}:id/one_button", BUTTON, "1", True),
                 (f"{PKG}:id/zero_button", BUTTON, "0", True), button(4, "➜ ACRE")],
    "06-length-list": [item("Nanometers")],
    "07-nanometers": field_set("Length", "nm", "m", "1e-9") + [button(10, "MORE…")],
    "08-weight-list": [item("Grains")],
    "09-grains": field_set("Weight", "gr", "kg", "6.479891e-5") + [button(10, "MORE…")],
}


def index(root=ROOT, scenes=lambda device: SCENES):
    data = {}
    for folder in sorted((root / "evidence").iterdir()):
        if not folder.is_dir():
            continue
        device = {}
        for scene, expected in scenes(folder.name).items():
            base = folder / scene
            nodes = [n.attrib for n in ET.parse(base.with_suffix(".xml")).iter("node")]
            with base.with_suffix(".png").open("rb") as capture:
                header = capture.read(24)
                assert header.startswith(b"\x89PNG\r\n\x1a\n")
                width, height = struct.unpack(">II", header[16:])
            checked = []
            for rid, kind, value, click in expected:
                matches = [n for n in nodes if n["package"] == PKG and n["enabled"] == "true"
                           and n["resource-id"] == rid and n["class"] == kind and n["text"] == value]
                assert len(matches) == 1, (base, rid, kind, value)
                match = matches[0]
                actionable = match["clickable"] == "true"
                assert not click or actionable, (base, rid, "not clickable")
                x, y, right, bottom = map(int, re.findall(r"-?\d+", match["bounds"]))
                assert 0 <= x < right <= width and 0 <= y < bottom <= height
                checked.append([rid, kind, value, actionable, [x, y, right - x, bottom - y]])
            device[scene] = {"width": width, "height": height, "nodes": checked}
        data[folder.name] = device
        print(folder.name, len(device), "screens,", sum(len(s["nodes"]) for s in device.values()),
              "native nodes verified")
    assert {"api26", "api36", "r8-api26"}.issubset(data)
    (root / "evidence.js").write_text("const evidence = " + json.dumps(
        data, ensure_ascii=False, separators=(",", ":")) + ";\n", encoding="utf-8")


if __name__ == "__main__":
    index()
