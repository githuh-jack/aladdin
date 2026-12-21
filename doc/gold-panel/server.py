#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Au99.99 黄金买卖面板：本地网页服务 + 上海黄金交易所数据代理"""

from __future__ import annotations

import argparse
import json
import threading
import time
import urllib.parse
import urllib.request
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Callable

INSTID = "Au99.99"
HISTORY_URL = "https://www.sge.com.cn/graph/Dailyhq"
QUOTE_URL = f"https://www.sge.com.cn/graph/quotations?instid={INSTID}"
ROOT = Path(__file__).resolve().parent
HISTORY_TTL = 300
LATEST_TTL = 15

_cache: dict[str, tuple[float, Any]] = {}
_cache_lock = threading.Lock()


def _fetch_json(url: str, data: dict[str, str] | None = None) -> Any:
    headers = {
        "User-Agent": (
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        ),
        "Referer": "https://www.sge.com.cn/sjzx/mrhq",
    }
    body = urllib.parse.urlencode(data).encode() if data else None
    if body is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    request = urllib.request.Request(url, data=body, headers=headers)
    with urllib.request.urlopen(request, timeout=20) as response:
        return json.loads(response.read().decode("utf-8"))


def _to_float(value: Any) -> float | None:
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def _cached(key: str, ttl: float, loader: Callable[[], Any]) -> Any:
    now = time.time()
    with _cache_lock:
        entry = _cache.get(key)
        if entry and now - entry[0] < ttl:
            return entry[1]
    try:
        value = loader()
    except Exception:
        with _cache_lock:
            entry = _cache.get(key)
        if entry:
            return entry[1]
        raise
    with _cache_lock:
        _cache[key] = (now, value)
    return value


def load_history() -> list[dict[str, Any]]:
    raw = _fetch_json(HISTORY_URL, {"instid": INSTID})
    rows = []
    for item in raw.get("time", []):
        if not isinstance(item, list) or len(item) < 5:
            continue
        open_, close, low, high = (_to_float(v) for v in item[1:5])
        if None in (open_, close, low, high):
            continue
        rows.append(
            {
                "date": str(item[0]),
                "open": open_,
                "close": close,
                "low": low,
                "high": high,
            }
        )
    rows.sort(key=lambda row: row["date"])
    return rows


def load_latest() -> dict[str, Any]:
    raw = _fetch_json(QUOTE_URL)
    points = []
    for stamp, value in zip(raw.get("times", []), raw.get("data", [])):
        price = _to_float(value)
        if price is not None:
            points.append((stamp, price))
    if not points:
        raise ValueError("上金所未返回有效报价")
    prices = [price for _, price in points]
    return {
        "price": prices[-1],
        "high": max(prices),
        "low": min(prices),
        "time": raw.get("now"),
        "stamp": raw.get("delaystr"),
        "instid": raw.get("heyue") or INSTID,
    }


class Handler(BaseHTTPRequestHandler):
    server_version = "GoldPanel/1.0"

    def do_GET(self) -> None:
        path = urllib.parse.urlparse(self.path).path
        if path in ("/", "/index.html"):
            self._send_file(ROOT / "index.html")
        elif path == "/api/snapshot":
            self._send_snapshot()
        elif path == "/favicon.ico":
            self.send_response(204)
            self.end_headers()
        else:
            self.send_error(404)

    def _send_file(self, path: Path) -> None:
        try:
            content = path.read_bytes()
        except OSError:
            self.send_error(500, "index.html not found")
            return
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)

    def _send_snapshot(self) -> None:
        payload: dict[str, Any] = {
            "source": "上海黄金交易所",
            "instid": INSTID,
            "fetched_at": time.strftime("%Y-%m-%d %H:%M:%S"),
        }
        errors = []
        try:
            payload["history"] = _cached("history", HISTORY_TTL, load_history)
        except Exception as exc:
            payload["history"] = []
            errors.append(f"历史成交价获取失败：{exc}")
        try:
            payload["latest"] = _cached("latest", LATEST_TTL, load_latest)
        except Exception as exc:
            payload["latest"] = None
            errors.append(f"最新价获取失败：{exc}")
        if errors:
            payload["error"] = "；".join(errors)
        self._send_json(payload)

    def _send_json(self, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt: str, *args: Any) -> None:
        print(f"[gold-panel] {self.address_string()} {fmt % args}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Au99.99 黄金买卖面板")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--no-open", action="store_true")
    args = parser.parse_args()

    server = None
    for port in range(args.port, args.port + 10):
        try:
            server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
            break
        except OSError:
            continue
    if server is None:
        raise SystemExit("没有可用端口")

    url = f"http://127.0.0.1:{server.server_port}/"
    print(f"黄金面板已启动：{url}")
    print("按 Ctrl+C 停止")
    if not args.no_open:
        threading.Timer(0.6, lambda: webbrowser.open(url)).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n已停止")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
