#!/usr/bin/env python3
"""Recheck actual 3.1.0 Smart and legacy controls for the offline viewer."""
from index_evidence import PKG, ROOT, SCENES, index, text


def smart_scenes(device):
    zh = device == "r8-api36"
    examples, height, fx = (("15-examples", "16-height", "21-buying-power")
                            if device.startswith("r8-")
                            else ("10-smart-examples", "11-smart-height", "12-smart-historical"))

    def field(query):
        return f"{PKG}:id/smart_query", "android.widget.EditText", query, False

    height_sample = "5英尺8英寸是多少厘米" if zh else "5 ft 8 in to cm"
    question = "1975年1美元换港币"
    return {
        examples: [text("smart_message", "试试这些换算" if zh else "Try an example"),
                   text("smart_value", height_sample),
                   text("smart_value", "一小时三十分钟换秒" if zh else "1 h 30 min to seconds")],
        height: [field(height_sample), text("smart_message", "合计 68 in" if zh else "Combined · 68 in"),
                 text("smart_value", "172.72 cm"), text("smart_value", "1.7272 m")],
        fx: [field(question), text("smart_value", "46.872085964 HKD")],
        **SCENES,
    }


if __name__ == "__main__":
    index(ROOT / "3.1.0", smart_scenes)
