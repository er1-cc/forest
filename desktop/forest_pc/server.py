"""Local HTTP sync server for Forest PC.

Endpoints:
  GET  /api/ping  -> {"ok": true, "app": "Forest", "service": "Forest PC", "version": ...}
  POST /api/sync  -> body: Forest backup JSON, header X-Forest-Sync-Code: <6 digits>
"""

from __future__ import annotations

import hmac
import json
import socket
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from . import APP_NAME, __version__
from .store import BackupError, parse_backup

DEFAULT_PORT = 47821
PORT_TRIES = 10
PATH_PING = "/api/ping"
PATH_SYNC = "/api/sync"
HEADER_CODE = "X-Forest-Sync-Code"
MAX_BODY_BYTES = 16 * 1024 * 1024


def lan_ip() -> str:
    """Best guess for this computer's LAN address. Sends no packets."""
    for target in (("10.255.255.255", 1), ("192.168.0.1", 9), ("8.8.8.8", 53)):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            sock.connect(target)
            ip = sock.getsockname()[0]
            if ip and not ip.startswith("127."):
                return ip
        except OSError:
            pass
        finally:
            sock.close()
    try:
        ip = socket.gethostbyname(socket.gethostname())
        if ip and not ip.startswith("127."):
            return ip
    except OSError:
        pass
    return "127.0.0.1"


class _Handler(BaseHTTPRequestHandler):
    server_version = "ForestPC/" + __version__
    sys_version = ""
    timeout = 30

    # -- helpers --------------------------------------------------------
    def log_message(self, fmt, *args):  # keep the terminal quiet
        pass

    def _send_json(self, status: int, payload: dict):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        try:
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    # -- routes ---------------------------------------------------------
    def do_GET(self):
        path = self.path.split("?", 1)[0]
        if path == PATH_PING:
            self._send_json(200, {
                "ok": True,
                "app": APP_NAME,
                "service": "Forest PC",
                "version": __version__,
            })
        else:
            self._send_json(404, {"ok": False, "error": "not_found"})

    def do_POST(self):
        path = self.path.split("?", 1)[0]
        if path != PATH_SYNC:
            self._send_json(404, {"ok": False, "error": "not_found"})
            return
        forest = self.server.forest  # type: ignore[attr-defined]

        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            length = -1
        if length <= 0:
            self._send_json(400, {"ok": False, "error": "bad_data"})
            return
        if length > MAX_BODY_BYTES:
            self._send_json(413, {"ok": False, "error": "too_large"})
            return

        code = (self.headers.get(HEADER_CODE) or "").strip()
        if not forest.check_code(code):
            # Read the small request body so the phone can finish sending and
            # read the 403 reply (an early close can reset the connection).
            try:
                self.rfile.read(length)
            except OSError:
                pass
            self._send_json(403, {"ok": False, "error": "bad_code"})
            return

        try:
            raw = self.rfile.read(length)
        except OSError:
            return
        try:
            data = parse_backup(raw)
        except BackupError:
            self._send_json(400, {"ok": False, "error": "bad_data"})
            return

        try:
            stored = forest.accept_backup(data)
        except OSError:
            self._send_json(500, {"ok": False, "error": "server"})
            return

        self._send_json(200, {
            "ok": True,
            "events": len(stored["events"]),
            "tasks": len(stored["tasks"]),
            "notes": len(stored["notes"]),
            "syncedAt": stored["syncedAt"],
        })


class _Server(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True


class SyncServer:
    """Runs the HTTP listener in a background thread."""

    def __init__(self, store, on_sync=None, host="0.0.0.0", port=DEFAULT_PORT,
                 port_tries=PORT_TRIES, version=__version__):
        self.store = store
        self.on_sync = on_sync
        self.host = host
        self.base_port = port
        self.port_tries = port_tries
        self.version = version
        self.httpd = None
        self.thread = None
        self.error = None
        self._lock = threading.Lock()

    # Called by the HTTP handler thread.
    def check_code(self, code: str) -> bool:
        expected = self.store.load_config().get("code", "")
        return bool(expected) and hmac.compare_digest(code, expected)

    def accept_backup(self, data: dict) -> dict:
        with self._lock:
            stored = self.store.save_snapshot(data)
        callback = self.on_sync
        if callback is not None:
            try:
                callback(stored)
            except Exception:
                pass
        return stored

    def start(self):
        last_error = None
        tries = self.port_tries if self.base_port != 0 else 1
        for offset in range(tries):
            port = self.base_port + offset if self.base_port != 0 else 0
            try:
                httpd = _Server((self.host, port), _Handler)
            except OSError as exc:
                last_error = exc
                continue
            httpd.forest = self  # type: ignore[attr-defined]
            self.httpd = httpd
            self.port = httpd.server_address[1]
            self.thread = threading.Thread(target=httpd.serve_forever, kwargs={"poll_interval": 0.2},
                                           name="forest-pc-sync", daemon=True)
            self.thread.start()
            return self.port
        self.error = str(last_error) if last_error else "no port"
        raise OSError(self.error)

    def stop(self):
        httpd = self.httpd
        if httpd is None:
            return
        self.httpd = None
        try:
            httpd.shutdown()
        except Exception:
            pass
        try:
            httpd.server_close()
        except Exception:
            pass
        thread = self.thread
        if thread is not None:
            thread.join(timeout=2)
        self.thread = None

    def addresses(self):
        if self.httpd is None:
            return []
        ip = lan_ip()
        return [f"http://{ip}:{self.port}"]


def now_ms() -> int:
    return int(time.time() * 1000)
