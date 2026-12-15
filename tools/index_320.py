#!/usr/bin/env python3
"""Recheck native nodes, bounds and localization for the Equate 3.2.0 inspector."""
from index_evidence import BUTTON, PKG, ROOT, TEXT, button, index, item, text
from index_310 import smart_scenes

REGIONS = [
    ("zh", "货币", "智能换算", "行情"), ("hant", "貨幣", "智慧換算", "行情"),
    ("ja", "通貨", "スマート", "相場"), ("ko", "통화", "스마트", "환율"),
    ("es", "Moneda", "Inteligente", "Mercado"), ("fr", "Devises", "Express", "Cours"),
    ("de", "Währung", "Smart", "Kurse"), ("pt", "Moedas", "Inteligente", "Câmbio"),
    ("en", "Currency", "Smart", "Market"),
]


def scenes(device):
    if device != "languages":
        return smart_scenes(device)
    result = {
        "language-picker": [text("language_system", "Follow system"), text("language_auto", "Auto by IP"),
                            item("English"), item("简体中文"), item("繁體中文")],
        "home-zh": [],
        "daily-zh": [text("market_base", "USD"), text("market_target", "EUR"),
                     text("market_result", "0.924214417745 EUR"),
                     text("market_attribution", "欧洲央行 · 每日参考汇率"),
                     ("android:id/button1", BUTTON, "刷新", True)],
        "units-zh": [text("localized_unit", "纳米"), item("Nanometers")],
    }
    for tag, currency, smart, market in REGIONS:
        result["home-" + tag] = [
            (f"{PKG}:id/smart_convert", BUTTON, smart, True),
            ("", TEXT, currency, True), ("", TEXT, "Area", True),
            (f"{PKG}:id/market_button", TEXT, market, True),
            button(6, "USD/[1975]"), button(10, "MORE…")
        ]
    return result


if __name__ == "__main__":
    index(ROOT / "3.2.0", scenes)
