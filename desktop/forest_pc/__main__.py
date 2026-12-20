"""Entry point: python3 -m forest_pc [--version]."""

from __future__ import annotations

import argparse
import sys

from . import APP_NAME, __version__


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="forest-pc",
        description="Forest for Linux — sync events, to-dos and notes from the Forest app on your phone.",
    )
    parser.add_argument("--version", action="version", version=f"{APP_NAME} {__version__}")
    parser.parse_args(argv)

    from .store import Store
    from .ui import run_gui

    return run_gui(Store())


if __name__ == "__main__":
    sys.exit(main())
