"""Tests for Forest PC store, repeat rules and sync server."""

from __future__ import annotations

import json
import os
import socket
import sys
import tempfile
import unittest
import urllib.error
import urllib.request
from datetime import date
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from forest_pc.server import SyncServer  # noqa: E402
from forest_pc.store import (  # noqa: E402
    BackupError, Store, events_on, normalize_rule, occurrence_starts, parse_backup,
    short_date, spans_on, tasks_on,
)
from forest_pc.update import (  # noqa: E402
    RELEASES_LATEST_URL, check_for_update, is_newer_version, parse_update,
)


def sample_backup():
    return {
        "app": "Forest",
        "version": 1,
        "exportedAt": "2026-12-20T10:00:00Z",
        "events": [
            {
                "id": 1, "title": "Dentist", "note": "Bring card", "allDay": False,
                "startDate": "2026-12-21", "startTime": "09:30", "repeatRule": "none",
                "notifyEnabled": True, "offsets": "-10,0", "reminderTime": "09:00",
                "color": "red", "createdAt": 1000, "updatedAt": 2000,
            },
            {
                "id": 2, "title": "Standup", "note": "", "allDay": False,
                "startDate": "2026-12-14", "startTime": "10:00", "endTime": "10:15",
                "repeatRule": "weekdays", "notifyEnabled": False, "offsets": "",
                "reminderTime": "09:00", "color": "", "createdAt": 1000, "updatedAt": 2000,
            },
            {
                "id": 3, "title": "Trip", "note": "", "allDay": True,
                "startDate": "2026-12-19", "endDate": "2026-12-22", "repeatRule": "yearly",
                "notifyEnabled": False, "offsets": "", "reminderTime": "09:00",
                "color": "blue", "createdAt": 1000, "updatedAt": 2000,
            },
        ],
        "tasks": [
            {"id": 10, "title": "Pay rent", "note": "", "dueDate": "2026-12-20",
             "done": False, "repeatRule": "monthly", "tag": "home", "createdAt": 1, "updatedAt": 2},
            {"id": 11, "title": "Call mom", "note": "Ask about Sunday", "dueDate": "2026-12-19",
             "done": True, "completedAt": 1700000000000, "createdAt": 1, "updatedAt": 2},
            {"id": 12, "title": "Read book", "dueDate": "2026-12-20", "dueTime": "20:00",
             "done": False, "createdAt": 1, "updatedAt": 2},
        ],
        "notes": [
            {"id": 20, "title": "Ideas", "body": "# Plan\n- [ ] Buy milk\n**bold** text",
             "tag": "work", "pinned": True, "createdAt": 1, "updatedAt": 1700000000000},
        ],
        "holidayPrefs": [],
        "settings": {"language": "lt", "weekStart": "sunday", "theme": "dark"},
    }


class UpdateTests(unittest.TestCase):
    def test_version_compare(self):
        self.assertTrue(is_newer_version("1.17", "1.16"))
        self.assertTrue(is_newer_version("v1.16.1", "1.16"))
        self.assertFalse(is_newer_version("1.16", "1.16"))
        self.assertFalse(is_newer_version("1.15", "1.16"))
        self.assertFalse(is_newer_version("not-a-version", "1.16"))

    def test_parse_update_needs_newer_https_release(self):
        payload = {
            "tag_name": "v1.17",
            "html_url": "https://github.com/er1-cc/forest/releases/tag/v1.17",
        }
        info = parse_update(payload, "1.16")
        self.assertEqual(info["version"], "1.17")
        self.assertEqual(info["url"], payload["html_url"])
        self.assertIsNone(parse_update(payload, "1.17"))
        self.assertIsNone(parse_update({"tag_name": "v1.17", "html_url": "http://bad"}, "1.16"))

    def test_check_for_update_uses_release_feed(self):
        body = json.dumps({
            "tag_name": "v1.17",
            "html_url": "https://github.com/er1-cc/forest/releases/tag/v1.17",
        }).encode("utf-8")
        response = mock.MagicMock()
        response.status = 200
        response.read.return_value = body
        response.__enter__.return_value = response
        with mock.patch("forest_pc.update.urllib.request.urlopen", return_value=response) as urlopen:
            info = check_for_update("1.16")
        self.assertEqual(urlopen.call_args[0][0].full_url, RELEASES_LATEST_URL)
        self.assertEqual(info["version"], "1.17")
        with mock.patch("forest_pc.update.urllib.request.urlopen", side_effect=OSError("offline")):
            self.assertIsNone(check_for_update("1.16"))


class StoreTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.store = Store(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def test_parse_normalizes_backup(self):
        data = parse_backup(sample_backup())
        self.assertEqual(len(data["events"]), 3)
        self.assertEqual(data["events"][0]["color"], "red")
        self.assertEqual(data["events"][1]["endDate"], None)
        self.assertEqual(data["events"][2]["endTime"], None)
        self.assertEqual(data["tasks"][0]["tag"], "home")
        self.assertEqual(data["notes"][0]["pinned"], True)
        self.assertEqual(data["settings"]["language"], "lt")
        self.assertEqual(data["settings"]["weekStart"], "sunday")
        self.assertEqual(data["settings"]["theme"], "dark")

    def test_parse_rejects_bad_payloads(self):
        with self.assertRaises(BackupError):
            parse_backup(b"not json")
        with self.assertRaises(BackupError):
            parse_backup({"app": "Other", "version": 1})
        with self.assertRaises(BackupError):
            parse_backup({"app": "Forest", "version": 2})
        bad = sample_backup()
        bad["events"][0]["startDate"] = "21.12.2026"
        with self.assertRaises(BackupError):
            parse_backup(bad)
        bad = sample_backup()
        bad["tasks"][0]["dueTime"] = "25:99"
        with self.assertRaises(BackupError):
            parse_backup(bad)
        bad = sample_backup()
        bad["events"] = "nope"
        with self.assertRaises(BackupError):
            parse_backup(bad)

    def test_config_generates_six_digit_code_and_persists(self):
        config = self.store.load_config()
        self.assertEqual(len(config["code"]), 6)
        self.assertTrue(config["code"].isdigit())
        again = self.store.load_config()
        self.assertEqual(config["code"], again["code"])
        self.store.update_config(language="lt")
        self.assertEqual(self.store.load_config()["language"], "lt")

    def test_snapshot_roundtrip_and_synced_at(self):
        data = parse_backup(sample_backup())
        stored = self.store.save_snapshot(data)
        self.assertIsInstance(stored["syncedAt"], int)
        loaded = self.store.load_snapshot()
        self.assertEqual(len(loaded["events"]), 3)
        self.assertEqual(loaded["syncedAt"], stored["syncedAt"])
        # No temp files left behind.
        leftovers = [p.name for p in Path(self.tmp.name).iterdir() if p.name.endswith(".tmp")]
        self.assertEqual(leftovers, [])

    def test_corrupt_snapshot_is_ignored(self):
        Path(self.store.snapshot_path).write_text("{oops", encoding="utf-8")
        self.assertIsNone(self.store.load_snapshot())


class RepeatTests(unittest.TestCase):
    def test_normalize_rule(self):
        self.assertEqual(normalize_rule(" Daily "), "daily")
        self.assertEqual(normalize_rule("every_days:3"), "every_days:3")
        self.assertEqual(normalize_rule("every_days:0"), "none")
        self.assertEqual(normalize_rule("every_weeks:99"), "none")
        self.assertEqual(normalize_rule("on_weekdays:5,1,5"), "on_weekdays:5,1")
        self.assertEqual(normalize_rule("on_weekdays:9"), "none")
        self.assertEqual(normalize_rule("bogus"), "none")

    def test_weekday_occurrences(self):
        start = date(2026, 12, 14)  # Monday
        days = occurrence_starts(start, "weekdays", date(2026, 12, 14), date(2026, 12, 20))
        self.assertEqual(days, [date(2026, 12, d) for d in (14, 15, 16, 17, 18)])
        self.assertEqual(
            occurrence_starts(start, "biweekly", date(2026, 12, 14), date(2027, 1, 10)),
            [date(2026, 12, 14), date(2026, 12, 28)],
        )

    def test_monthly_clamps_to_month_end(self):
        start = date(2026, 1, 31)
        days = occurrence_starts(start, "monthly", date(2026, 1, 1), date(2026, 4, 30))
        self.assertEqual(days, [date(2026, 1, 31), date(2026, 2, 28), date(2026, 3, 31), date(2026, 4, 30)])

    def test_custom_weekdays(self):
        start = date(2026, 12, 1)
        days = occurrence_starts(start, "on_weekdays:1,3,5", date(2026, 12, 1), date(2026, 12, 8))
        self.assertEqual([d.day for d in days], [2, 4, 7])
        self.assertEqual([d.weekday() for d in days], [2, 4, 0])

    def test_multi_day_spans(self):
        start = date(2026, 12, 19)
        end = date(2026, 12, 22)
        self.assertTrue(spans_on(start, "yearly", end, date(2026, 12, 20)))
        self.assertTrue(spans_on(start, "yearly", end, date(2026, 12, 22)))
        self.assertFalse(spans_on(start, "yearly", end, date(2026, 12, 23)))
        self.assertFalse(spans_on(start, "yearly", end, date(2026, 12, 18)))

    def test_short_date_uses_english_months(self):
        self.assertEqual(short_date(date(2026, 12, 21), "en"), "21 Dec 2026")
        self.assertEqual(short_date(date(2026, 12, 21), "lt"), "2026-12-21")

    def test_events_and_tasks_on_day(self):
        data = parse_backup(sample_backup())
        day = date(2026, 12, 21)  # Monday
        titles = [e["title"] for e, _ in events_on(data, day)]
        self.assertEqual(titles, ["Trip", "Dentist", "Standup"])
        self.assertEqual([t["title"] for t in tasks_on(data, date(2026, 12, 20))], ["Read book", "Pay rent"])
        sunday = events_on(data, date(2026, 12, 20))
        self.assertEqual([e["title"] for e, _ in sunday], ["Trip"])


class ServerTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.store = Store(self.tmp.name)
        self.config = self.store.load_config()
        self.synced = []
        self.server = SyncServer(self.store, on_sync=lambda d: self.synced.append(d), host="127.0.0.1", port=0)
        self.port = self.server.start()
        self.base = f"http://127.0.0.1:{self.port}"

    def tearDown(self):
        self.server.stop()
        self.tmp.cleanup()

    def _request(self, path, method="GET", body=None, headers=None):
        req = urllib.request.Request(self.base + path, data=body, method=method, headers=headers or {})
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_ping(self):
        status, body = self._request("/api/ping")
        self.assertEqual(status, 200)
        self.assertEqual(body["app"], "Forest")
        self.assertEqual(body["service"], "Forest PC")
        self.assertTrue(body["ok"])

    def test_sync_requires_code(self):
        body = json.dumps(sample_backup()).encode("utf-8")
        status, resp = self._request("/api/sync", "POST", body, {"Content-Type": "application/json"})
        self.assertEqual(status, 403)
        self.assertEqual(resp, {"ok": False, "error": "bad_code"})
        status, resp = self._request("/api/sync", "POST", body, {
            "Content-Type": "application/json", "X-Forest-Sync-Code": "000000" if self.config["code"] != "000000" else "111111",
        })
        self.assertEqual(status, 403)
        self.assertIsNone(self.store.load_snapshot())

    def test_sync_success_and_wrong_payload(self):
        headers = {"Content-Type": "application/json", "X-Forest-Sync-Code": self.config["code"]}
        status, resp = self._request("/api/sync", "POST", b"{broken", headers)
        self.assertEqual(status, 400)
        self.assertEqual(resp["error"], "bad_data")

        status, resp = self._request("/api/sync", "POST", json.dumps(sample_backup()).encode("utf-8"), headers)
        self.assertEqual(status, 200)
        self.assertTrue(resp["ok"])
        self.assertEqual((resp["events"], resp["tasks"], resp["notes"]), (3, 3, 1))
        self.assertIsInstance(resp["syncedAt"], int)
        self.assertEqual(len(self.synced), 1)
        loaded = self.store.load_snapshot()
        self.assertEqual(loaded["events"][0]["title"], "Dentist")
        self.assertEqual(loaded["syncedAt"], resp["syncedAt"])

    def test_bad_code_reads_full_body_before_reply(self):
        sock = socket.create_connection(("127.0.0.1", self.port), timeout=5)
        try:
            payload = b"x" * (1024 * 1024)
            headers = (
                "POST /api/sync HTTP/1.1\r\nHost: 127.0.0.1\r\n"
                "X-Forest-Sync-Code: 000000\r\n"
                f"Content-Length: {len(payload)}\r\n\r\n"
            )
            sock.sendall(headers.encode("ascii"))
            sock.sendall(payload)
            chunks = []
            while True:
                chunk = sock.recv(4096)
                if not chunk:
                    break
                chunks.append(chunk)
            data = b"".join(chunks).decode("ascii", "replace")
            self.assertIn("403", data.splitlines()[0])
            self.assertIn("bad_code", data)
        finally:
            sock.close()

    def test_too_large_request(self):
        sock = socket.create_connection(("127.0.0.1", self.port), timeout=5)
        try:
            request = (
                "POST /api/sync HTTP/1.1\r\nHost: 127.0.0.1\r\n"
                f"X-Forest-Sync-Code: {self.config['code']}\r\n"
                f"Content-Length: {17 * 1024 * 1024}\r\n\r\n"
            )
            sock.sendall(request.encode("ascii"))
            chunks = []
            while True:
                chunk = sock.recv(4096)
                if not chunk:
                    break
                chunks.append(chunk)
            data = b"".join(chunks).decode("ascii", "replace")
            self.assertIn("413", data.splitlines()[0])
            self.assertIn("too_large", data)
        finally:
            sock.close()

    def test_new_code_replaces_old(self):
        headers = {"Content-Type": "application/json", "X-Forest-Sync-Code": self.config["code"]}
        self.store.update_config(code="654321")
        status, resp = self._request("/api/sync", "POST", json.dumps(sample_backup()).encode("utf-8"), headers)
        self.assertEqual(status, 403)
        headers["X-Forest-Sync-Code"] = "654321"
        status, resp = self._request("/api/sync", "POST", json.dumps(sample_backup()).encode("utf-8"), headers)
        self.assertEqual(status, 200)

    def test_unknown_path(self):
        status, resp = self._request("/api/nope")
        self.assertEqual(status, 404)
        self.assertEqual(resp["error"], "not_found")


if __name__ == "__main__":
    unittest.main()
