"""Data model, backup parsing, repeat rules and local storage for Forest PC.

The backup JSON format is the same one used by the Android app (BackupCodec).
The PC keeps a single snapshot and replaces it on each sync from the phone.
"""

from __future__ import annotations

import calendar
import json
import os
import re
import secrets
import tempfile
import time
from datetime import date
from pathlib import Path

# ---------------------------------------------------------------------------
# Small helpers
# ---------------------------------------------------------------------------

ISO_DATE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
TIME_VALUE = re.compile(r"^([01]\d|2[0-3]):([0-5]\d)$")

EVENT_COLORS = {
    "": None,
    "red": "#E5534B",
    "orange": "#E08A2E",
    "yellow": "#C9A227",
    "green": "#2E9B5B",
    "blue": "#3579D6",
    "purple": "#8B5CF6",
    "pink": "#D65A9A",
}

ACCENTS = {"forest", "ocean", "sunset", "berry"}
FONTS = {"default", "rounded", "serif"}
WEEK_STARTS = {"monday", "sunday"}
THEMES = {"system", "light", "dark"}
LANGUAGES = {"system", "en", "lt"}

DEFAULT_SETTINGS = {
    "language": "system",
    "theme": "dark",
    "dynamicColor": False,
    "accent": "forest",
    "font": "default",
    "weekStart": "monday",
    "defaultOffsets": "-10,0",
    "defaultTime": "09:00",
}


class BackupError(ValueError):
    """Raised when a payload is not a valid Forest backup."""


def _str(value, default="", max_len=None):
    if value is None:
        return default
    if not isinstance(value, str):
        value = str(value)
    if max_len is not None and len(value) > max_len:
        value = value[:max_len]
    return value


def _bool(value, default=False):
    if isinstance(value, bool):
        return value
    return default


def _int(value, default=0):
    if isinstance(value, bool):
        return default
    if isinstance(value, (int, float)):
        return int(value)
    return default


def _opt_int(value):
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        return int(value)
    return None


def _id(value):
    if value is None:
        raise BackupError("missing id")
    if isinstance(value, bool):
        raise BackupError("bad id")
    if isinstance(value, (int, float)):
        return str(int(value))
    if isinstance(value, str) and value.strip():
        return value.strip()
    raise BackupError("bad id")


def _date(value, field, required=True):
    if value is None or value == "":
        if required:
            raise BackupError("missing " + field)
        return None
    text = _str(value).strip()
    if not ISO_DATE.match(text):
        raise BackupError("bad " + field)
    try:
        date.fromisoformat(text)
    except ValueError as exc:
        raise BackupError("bad " + field) from exc
    return text


def _time(value, field):
    if value is None or value == "":
        return None
    text = _str(value).strip()
    match = TIME_VALUE.match(text)
    if not match:
        raise BackupError("bad " + field)
    return text


# ---------------------------------------------------------------------------
# Repeat rules (port of app/src/main/java/com/forest/app/domain/RepeatRules.kt)
# ---------------------------------------------------------------------------

R_NONE = "none"
R_DAILY = "daily"
R_WEEKDAYS = "weekdays"
R_WEEKLY = "weekly"
R_BIWEEKLY = "biweekly"
R_MONTHLY = "monthly"
R_QUARTERLY = "quarterly"
R_YEARLY = "yearly"
R_ALL = {
    R_NONE, R_DAILY, R_WEEKDAYS, R_WEEKLY, R_BIWEEKLY,
    R_MONTHLY, R_QUARTERLY, R_YEARLY,
}
P_DAYS = "every_days:"
P_WEEKS = "every_weeks:"
P_MONTHS = "every_months:"
P_WEEKDAYS = "on_weekdays:"


def _parse_int(text):
    try:
        return int(text)
    except (TypeError, ValueError):
        return None


def normalize_rule(raw):
    value = (raw or "").strip().lower() if isinstance(raw, str) else ""
    if value in R_ALL:
        return value
    if value.startswith(P_DAYS):
        n = _parse_int(value[len(P_DAYS):])
        return f"{P_DAYS}{n}" if n is not None and 1 <= n <= 365 else R_NONE
    if value.startswith(P_WEEKS):
        n = _parse_int(value[len(P_WEEKS):])
        return f"{P_WEEKS}{n}" if n is not None and 1 <= n <= 52 else R_NONE
    if value.startswith(P_MONTHS):
        n = _parse_int(value[len(P_MONTHS):])
        return f"{P_MONTHS}{n}" if n is not None and 1 <= n <= 24 else R_NONE
    if value.startswith(P_WEEKDAYS):
        parts = value[len(P_WEEKDAYS):].split(",")
        days = []
        for part in parts:
            n = _parse_int(part.strip())
            if n is None or n < 1 or n > 7:
                return R_NONE
            if n not in days:
                days.append(n)
        if not days:
            return R_NONE
        return P_WEEKDAYS + ",".join(str(d) for d in days)
    return R_NONE


def selected_weekdays(rule):
    clean = normalize_rule(rule)
    if clean == R_WEEKDAYS:
        return {1, 2, 3, 4, 5}
    if clean == R_DAILY:
        return {1, 2, 3, 4, 5, 6, 7}
    if not clean.startswith(P_WEEKDAYS):
        return set()
    return {
        n for n in (_parse_int(p) for p in clean[len(P_WEEKDAYS):].split(","))
        if n is not None and 1 <= n <= 7
    }


def _clamped(year, month, day):
    length = calendar.monthrange(year, month)[1]
    return date(year, month, min(day, length))


def _add_months(day, months):
    index = day.year * 12 + (day.month - 1) + months
    return index // 12, index % 12 + 1


def occurrence_starts(start, rule, from_day, to_day, limit=500):
    clean = normalize_rule(rule)
    if to_day < from_day or to_day < start:
        return []
    lower = start if from_day < start else from_day
    result = []

    def add_if_in_range(d):
        if d > to_day:
            return False
        if d >= lower and len(result) < limit:
            result.append(d)
        return len(result) < limit

    def add_by_day_step(step):
        diff = (lower - start).days
        jumps = 0 if diff <= 0 else (diff + step - 1) // step
        d = start.fromordinal(start.toordinal() + jumps * step)
        while d <= to_day and len(result) < limit:
            if not add_if_in_range(d):
                break
            d = d.fromordinal(d.toordinal() + step)

    def add_by_month_step(step_months):
        index = 0
        while index < 10000 and len(result) < limit:
            year, month = _add_months(date(start.year, start.month, 1), index * step_months)
            d = _clamped(year, month, start.day)
            if d > to_day:
                break
            add_if_in_range(d)
            index += 1

    if clean == R_NONE:
        if start >= from_day and start <= to_day:
            result.append(start)
    elif clean == R_DAILY:
        add_by_day_step(1)
    elif clean == R_WEEKLY:
        add_by_day_step(7)
    elif clean == R_BIWEEKLY:
        add_by_day_step(14)
    elif clean == R_WEEKDAYS:
        d = lower
        while d.isoweekday() >= 6:
            d = d.fromordinal(d.toordinal() + 1)
        while d <= to_day and len(result) < limit:
            if not add_if_in_range(d):
                break
            d = d.fromordinal(d.toordinal() + 1)
            while d.isoweekday() >= 6:
                d = d.fromordinal(d.toordinal() + 1)
    elif clean == R_MONTHLY:
        add_by_month_step(1)
    elif clean == R_QUARTERLY:
        add_by_month_step(3)
    elif clean == R_YEARLY:
        year = start.year
        while len(result) < limit:
            d = _clamped(year, start.month, start.day)
            if d > to_day:
                break
            if d >= start:
                add_if_in_range(d)
            year += 1
    elif clean.startswith(P_DAYS):
        add_by_day_step(_parse_int(clean[len(P_DAYS):]) or 1)
    elif clean.startswith(P_WEEKS):
        add_by_day_step((_parse_int(clean[len(P_WEEKS):]) or 1) * 7)
    elif clean.startswith(P_MONTHS):
        add_by_month_step(_parse_int(clean[len(P_MONTHS):]) or 1)
    elif clean.startswith(P_WEEKDAYS):
        days = selected_weekdays(clean)
        d = lower
        while d <= to_day and len(result) < limit:
            if d.isoweekday() in days:
                if not add_if_in_range(d):
                    break
            d = d.fromordinal(d.toordinal() + 1)
    return result


def occurrence_start_for_day(start, rule, end_day, day):
    duration = (end_day - start).days if end_day is not None and end_day > start else 0
    first_allowed = date.fromordinal(day.toordinal() - duration)
    starts = occurrence_starts(start, rule, first_allowed, day, limit=max(duration + 2, 2))
    if not starts:
        return None
    if day in starts:
        return day
    return starts[-1]


def spans_on(start, rule, end_day, day):
    return occurrence_start_for_day(start, rule, end_day, day) is not None


# ---------------------------------------------------------------------------
# Backup parsing / normalization
# ---------------------------------------------------------------------------


def _normalize_event(obj):
    if not isinstance(obj, dict):
        raise BackupError("event must be an object")
    return {
        "id": _id(obj.get("id")),
        "title": _str(obj.get("title"), "", 2000),
        "note": _str(obj.get("note"), "", 20000),
        "allDay": _bool(obj.get("allDay"), False),
        "startDate": _date(obj.get("startDate"), "startDate"),
        "startTime": _time(obj.get("startTime"), "startTime"),
        "endDate": _date(obj.get("endDate"), "endDate", required=False),
        "endTime": _time(obj.get("endTime"), "endTime"),
        "repeatRule": normalize_rule(obj.get("repeatRule")),
        "notifyEnabled": _bool(obj.get("notifyEnabled"), False),
        "offsets": _str(obj.get("offsets"), "", 500),
        "reminderTime": _str(obj.get("reminderTime"), "09:00", 10),
        "color": (lambda c: c if c in EVENT_COLORS else "")(_str(obj.get("color"), "").strip().lower()),
        "createdAt": _int(obj.get("createdAt")),
        "updatedAt": _int(obj.get("updatedAt")),
    }


def _normalize_task(obj):
    if not isinstance(obj, dict):
        raise BackupError("task must be an object")
    return {
        "id": _id(obj.get("id")),
        "title": _str(obj.get("title"), "", 2000),
        "note": _str(obj.get("note"), "", 20000),
        "dueDate": _date(obj.get("dueDate"), "dueDate", required=False),
        "dueTime": _time(obj.get("dueTime"), "dueTime"),
        "done": _bool(obj.get("done"), False),
        "repeatRule": normalize_rule(obj.get("repeatRule")),
        "tag": _str(obj.get("tag"), "", 200),
        "notifyEnabled": _bool(obj.get("notifyEnabled"), False),
        "offsets": _str(obj.get("offsets"), "", 500),
        "reminderTime": _str(obj.get("reminderTime"), "09:00", 10),
        "completedAt": _opt_int(obj.get("completedAt")),
        "createdAt": _int(obj.get("createdAt")),
        "updatedAt": _int(obj.get("updatedAt")),
    }


def _normalize_note(obj):
    if not isinstance(obj, dict):
        raise BackupError("note must be an object")
    return {
        "id": _id(obj.get("id")),
        "title": _str(obj.get("title"), "", 2000),
        "body": _str(obj.get("body"), "", 200000),
        "tag": _str(obj.get("tag"), "", 200),
        "pinned": _bool(obj.get("pinned"), False),
        "createdAt": _int(obj.get("createdAt")),
        "updatedAt": _int(obj.get("updatedAt")),
    }


def _normalize_holiday_pref(obj):
    if not isinstance(obj, dict):
        raise BackupError("holidayPref must be an object")
    return {
        "holidayId": _str(obj.get("holidayId"), "", 100),
        "notifyEnabled": _bool(obj.get("notifyEnabled"), False),
        "offsets": _str(obj.get("offsets"), "", 500),
        "reminderTime": _str(obj.get("reminderTime"), "09:00", 10),
    }


def _normalize_settings(obj):
    result = dict(DEFAULT_SETTINGS)
    if not isinstance(obj, dict):
        return result
    language = _str(obj.get("language"), "system").strip().lower()
    result["language"] = language if language in LANGUAGES else "system"
    theme = _str(obj.get("theme"), "dark").strip().lower()
    result["theme"] = theme if theme in THEMES else "dark"
    result["dynamicColor"] = _bool(obj.get("dynamicColor"), False)
    accent = _str(obj.get("accent"), "forest").strip().lower()
    result["accent"] = accent if accent in ACCENTS else "forest"
    font = _str(obj.get("font"), "default").strip().lower()
    result["font"] = font if font in FONTS else "default"
    week_start = _str(obj.get("weekStart"), "monday").strip().lower()
    result["weekStart"] = week_start if week_start in WEEK_STARTS else "monday"
    result["defaultOffsets"] = _str(obj.get("defaultOffsets"), DEFAULT_SETTINGS["defaultOffsets"], 500)
    result["defaultTime"] = _str(obj.get("defaultTime"), DEFAULT_SETTINGS["defaultTime"], 10)
    return result


MAX_ITEMS = 100_000


def parse_backup(raw) -> dict:
    """Validate and normalize a Forest backup object. Raises BackupError."""
    if isinstance(raw, (bytes, bytearray)):
        try:
            raw = json.loads(raw.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError) as exc:
            raise BackupError("bad json") from exc
    if isinstance(raw, str):
        try:
            raw = json.loads(raw)
        except json.JSONDecodeError as exc:
            raise BackupError("bad json") from exc
    if not isinstance(raw, dict):
        raise BackupError("not an object")
    if raw.get("app") != "Forest":
        raise BackupError("not a Forest backup")
    version = raw.get("version")
    if isinstance(version, bool) or not isinstance(version, int) or version != 1:
        raise BackupError("unsupported version")

    def items(key, normalizer):
        value = raw.get(key, [])
        if value is None:
            value = []
        if not isinstance(value, list):
            raise BackupError("bad " + key)
        if len(value) > MAX_ITEMS:
            raise BackupError("too many " + key)
        return [normalizer(item) for item in value]

    return {
        "app": "Forest",
        "version": 1,
        "exportedAt": _str(raw.get("exportedAt"), "", 64),
        "events": items("events", _normalize_event),
        "tasks": items("tasks", _normalize_task),
        "notes": items("notes", _normalize_note),
        "holidayPrefs": items("holidayPrefs", _normalize_holiday_pref),
        "settings": _normalize_settings(raw.get("settings")),
    }


# ---------------------------------------------------------------------------
# Local storage
# ---------------------------------------------------------------------------


def default_data_dir() -> Path:
    override = os.environ.get("FOREST_PC_DATA_HOME")
    if override:
        return Path(override)
    base = os.environ.get("XDG_DATA_HOME") or os.path.join(os.path.expanduser("~"), ".local", "share")
    return Path(base) / "forest-pc"


def _atomic_write_json(path: Path, value, private=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=path.name + ".", suffix=".tmp", dir=str(path.parent))
    try:
        if private:
            try:
                os.chmod(tmp_name, 0o600)
            except OSError:
                pass
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            json.dump(value, fh, ensure_ascii=False, separators=(",", ":"))
            fh.flush()
            os.fsync(fh.fileno())
        os.replace(tmp_name, path)
    except BaseException:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise


def new_pairing_code() -> str:
    return f"{secrets.randbelow(1_000_000):06d}"


class Store:
    """Holds the PC snapshot (forest.json) and settings (config.json)."""

    def __init__(self, data_dir=None):
        self.dir = Path(data_dir) if data_dir else default_data_dir()
        self.dir.mkdir(parents=True, exist_ok=True)
        self.snapshot_path = self.dir / "forest.json"
        self.config_path = self.dir / "config.json"

    # -- config ---------------------------------------------------------
    def load_config(self) -> dict:
        config = {"code": "", "language": ""}
        try:
            with open(self.config_path, "r", encoding="utf-8") as fh:
                raw = json.load(fh)
            if isinstance(raw, dict):
                code = _str(raw.get("code"), "").strip()
                if re.fullmatch(r"\d{6}", code):
                    config["code"] = code
                language = _str(raw.get("language"), "").strip().lower()
                if language in ("en", "lt"):
                    config["language"] = language
        except (OSError, ValueError):
            pass
        if not config["code"]:
            config["code"] = new_pairing_code()
            self.save_config(config)
        return config

    def save_config(self, config: dict):
        clean = {
            "code": config.get("code", ""),
            "language": config.get("language", "") if config.get("language") in ("en", "lt") else "",
        }
        _atomic_write_json(self.config_path, clean, private=True)

    def update_config(self, **changes):
        config = self.load_config()
        config.update(changes)
        self.save_config(config)
        return config

    # -- snapshot -------------------------------------------------------
    def load_snapshot(self):
        try:
            with open(self.snapshot_path, "r", encoding="utf-8") as fh:
                raw = json.load(fh)
        except (OSError, ValueError):
            return None
        try:
            data = parse_backup(raw)
        except BackupError:
            return None
        synced = raw.get("syncedAt") if isinstance(raw, dict) else None
        data["syncedAt"] = synced if isinstance(synced, int) else None
        return data

    def save_snapshot(self, data: dict):
        stored = dict(data)
        stored["syncedAt"] = int(time.time() * 1000)
        _atomic_write_json(self.snapshot_path, stored)
        return stored

    def empty_snapshot(self) -> dict:
        return {
            "app": "Forest",
            "version": 1,
            "exportedAt": "",
            "events": [],
            "tasks": [],
            "notes": [],
            "holidayPrefs": [],
            "settings": dict(DEFAULT_SETTINGS),
            "syncedAt": None,
        }


# ---------------------------------------------------------------------------
# Queries used by the UI
# ---------------------------------------------------------------------------

DAY_NAMES_EN = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"]
DAY_NAMES_LT = ["Pirmadienis", "Antradienis", "Trečiadienis", "Ketvirtadienis", "Penktadienis", "Šeštadienis", "Sekmadienis"]
MONTHS_EN = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"]
MONTHS_LT = ["sausis", "vasaris", "kovas", "balandis", "gegužė", "birželis", "liepa", "rugpjūtis", "rugsėjis", "spalis", "lapkritis", "gruodis"]
MONTHS_LT_GEN = ["sausio", "vasario", "kovo", "balandžio", "gegužės", "birželio", "liepos", "rugpjūčio", "rugsėjo", "spalio", "lapkričio", "gruodžio"]
WEEKDAYS_SHORT_EN = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
WEEKDAYS_SHORT_LT = ["Pr", "An", "Tr", "Kt", "Pn", "Št", "Sk"]


def month_title(year: int, month: int, lang: str) -> str:
    if lang == "lt":
        return f"{year} m. {MONTHS_LT[month - 1]}"
    return f"{MONTHS_EN[month - 1]} {year}"


def day_heading(d: date, lang: str) -> str:
    if lang == "lt":
        return f"{DAY_NAMES_LT[d.weekday()]}, {MONTHS_LT_GEN[d.month - 1]} {d.day} d."
    return f"{DAY_NAMES_EN[d.weekday()]}, {d.day} {MONTHS_EN[d.month - 1]}"


def short_date(d: date, lang: str) -> str:
    if lang == "lt":
        return f"{d.year}-{d.month:02d}-{d.day:02d}"
    return f"{d.day:02d} {MONTHS_EN[d.month - 1][:3]} {d.year}"


def format_timestamp(ms, lang: str) -> str:
    if not ms:
        return ""
    try:
        dt = time.localtime(ms / 1000)
        if lang == "lt":
            return f"{dt.tm_year}-{dt.tm_mon:02d}-{dt.tm_mday:02d} {dt.tm_hour:02d}:{dt.tm_min:02d}"
        month = MONTHS_EN[dt.tm_mon - 1][:3]
        return f"{dt.tm_mday} {month} {dt.tm_year}, {dt.tm_hour:02d}:{dt.tm_min:02d}"
    except (OverflowError, ValueError, OSError):
        return ""


def event_occurrence_on(event: dict, day: date):
    """Start date of the occurrence covering `day`, or None."""
    start = date.fromisoformat(event["startDate"])
    end = date.fromisoformat(event["endDate"]) if event.get("endDate") else None
    return occurrence_start_for_day(start, event.get("repeatRule", R_NONE), end, day)


def events_on(data: dict, day: date):
    """Events that occur on `day`, sorted all-day first, then by start time."""
    result = []
    for event in data.get("events", []):
        occ = event_occurrence_on(event, day)
        if occ is not None:
            result.append((event, occ))

    def sort_key(item):
        event, occ = item
        return (
            0 if event.get("allDay") else 1,
            event.get("startTime") or "",
            occ,
            event.get("title", "").lower(),
        )

    return sorted(result, key=sort_key)


def event_time_label(event: dict, occ: date, lang: str) -> str:
    if event.get("allDay"):
        return "Visą dieną" if lang == "lt" else "All day"
    start_time = event.get("startTime") or ""
    start = date.fromisoformat(event["startDate"])
    end_date = date.fromisoformat(event["endDate"]) if event.get("endDate") else None
    end_time = event.get("endTime")
    days = (end_date - occ).days if end_date and end_date > occ else 0
    if days > 0:
        start_date = occ
        end_label = short_date(occ.fromordinal(occ.toordinal() + days), lang)
        if end_time:
            end_label += " " + end_time
        start_label = short_date(start_date, lang) + (" " + start_time if start_time else "")
        return f"{start_label} – {end_label}"
    if end_time and start_time and end_time != start_time:
        return f"{start_time} – {end_time}"
    return start_time or ""


def tasks_on(data: dict, day: date):
    result = [t for t in data.get("tasks", []) if t.get("dueDate") == day.isoformat()]
    return sorted(result, key=lambda t: (t.get("dueTime") or "99:99", t.get("title", "").lower()))


def event_color(event: dict, fallback: str = "#4CAF7A") -> str:
    return EVENT_COLORS.get(event.get("color", "")) or fallback
