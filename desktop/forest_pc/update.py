"""Check GitHub Releases for a newer Forest for Linux version."""

from __future__ import annotations

import json
import urllib.request

from . import __version__

RELEASES_LATEST_URL = "https://api.github.com/repos/er1-cc/forest/releases/latest"
MAX_RESPONSE_BYTES = 256 * 1024


def parse_version(value: str) -> list[int]:
    clean = str(value or "").strip().removeprefix("v")
    for index, char in enumerate(clean):
        if char not in "0123456789.":
            clean = clean[:index]
            break
    parts = []
    for piece in clean.split("."):
        if not piece.isdigit():
            break
        parts.append(int(piece))
    return parts


def is_newer_version(remote: str, current: str) -> bool:
    remote_parts = parse_version(remote)
    current_parts = parse_version(current)
    if not remote_parts:
        return False
    for index in range(max(len(remote_parts), len(current_parts))):
        remote_part = remote_parts[index] if index < len(remote_parts) else 0
        current_part = current_parts[index] if index < len(current_parts) else 0
        if remote_part != current_part:
            return remote_part > current_part
    return False


def parse_update(payload, current_version: str = __version__) -> dict | None:
    if not isinstance(payload, dict):
        return None
    tag = str(payload.get("tag_name") or "").strip().removeprefix("v")
    if not tag or not is_newer_version(tag, current_version):
        return None
    url = payload.get("html_url")
    if not isinstance(url, str) or not url.startswith("https://"):
        return None
    return {"version": tag, "url": url}


def check_for_update(current_version: str = __version__, timeout: float = 10.0) -> dict | None:
    request = urllib.request.Request(
        RELEASES_LATEST_URL,
        headers={
            "User-Agent": f"Forest-Linux/{current_version}",
            "Accept": "application/vnd.github+json",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            if response.status != 200:
                return None
            raw = response.read(MAX_RESPONSE_BYTES)
        payload = json.loads(raw.decode("utf-8"))
    except (OSError, ValueError):
        return None
    return parse_update(payload, current_version)
