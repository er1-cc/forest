"""PySide6 user interface for Forest for Linux."""

from __future__ import annotations

import calendar
import html
import re
import threading
from datetime import date

from PySide6.QtCore import QObject, QPointF, QRectF, QSize, Qt, QTimer, Signal
from PySide6.QtGui import QColor, QFont, QFontMetrics, QIcon, QPainter, QPainterPath, QPen, QPixmap
from PySide6.QtWidgets import (
    QApplication, QButtonGroup, QCheckBox, QFrame, QHBoxLayout, QLabel, QLineEdit,
    QListWidget, QListWidgetItem, QMainWindow, QPushButton, QScrollArea, QSizePolicy,
    QStackedWidget, QTextBrowser, QVBoxLayout, QWidget,
)

from . import APP_NAME, __version__
from .i18n import repeat_label, tr
from .server import SyncServer
from .store import (
    DAY_NAMES_EN, DAY_NAMES_LT, MONTHS_EN, MONTHS_LT, WEEKDAYS_SHORT_EN,
    WEEKDAYS_SHORT_LT, Store, day_heading, event_color, event_occurrence_on,
    event_time_label, events_on, format_timestamp, month_title, new_pairing_code,
    short_date, tasks_on,
)
from .update import check_for_update

# Palette
BG = "#0B120E"
SIDEBAR_BG = "#0E1712"
PANEL = "#111A15"
PANEL2 = "#16231C"
BORDER = "#22352A"
TEXT = "#E8F1EC"
MUTED = "#93A89B"
ACCENT = "#4CAF7A"
ACCENT_BRIGHT = "#5FC28D"
ON_ACCENT = "#08120C"
ERROR = "#E5534B"

STYLE_SHEET = f"""
QMainWindow, QWidget#root {{ background: {BG}; }}
QWidget {{ color: {TEXT}; font-size: 14px; }}
QFrame#sidebar {{ background: {SIDEBAR_BG}; border-right: 1px solid {BORDER}; }}
QLabel#brand {{ font-size: 21px; font-weight: 700; }}
QLabel#subtitle {{ color: {MUTED}; font-size: 12px; }}
QLabel#pageTitle {{ font-size: 25px; font-weight: 700; }}
QLabel#pageSubtitle {{ color: {MUTED}; font-size: 13px; }}
QLabel#muted {{ color: {MUTED}; }}
QLabel#smallMuted {{ color: {MUTED}; font-size: 12px; }}
QLabel#sectionLabel {{ color: {MUTED}; font-size: 12px; font-weight: 600; }}
QLabel#errorLabel {{ color: {ERROR}; font-size: 12px; }}
QLabel#okLabel {{ color: {ACCENT}; font-size: 12px; }}
QFrame#card {{ background: {PANEL}; border: 1px solid {BORDER}; border-radius: 16px; }}
QFrame#row {{ background: {PANEL}; border: 1px solid {BORDER}; border-radius: 12px; }}
QFrame#stepRow {{ background: {PANEL2}; border-radius: 12px; }}
QPushButton#nav {{
    text-align: left; padding: 10px 14px; border-radius: 12px;
    background: transparent; border: none; color: #C7D6CD; font-size: 14px;
}}
QPushButton#nav:hover {{ background: {PANEL2}; }}
QPushButton#nav:checked {{ background: rgba(76, 175, 122, 0.18); color: {ACCENT_BRIGHT}; font-weight: 600; }}
QPushButton#primary {{
    background: {ACCENT}; color: {ON_ACCENT}; border: none; border-radius: 10px;
    padding: 9px 16px; font-weight: 600;
}}
QPushButton#primary:hover {{ background: {ACCENT_BRIGHT}; }}
QPushButton#ghost {{
    background: {PANEL2}; color: {TEXT}; border: 1px solid {BORDER};
    border-radius: 10px; padding: 8px 14px;
}}
QPushButton#ghost:hover {{ border: 1px solid {ACCENT}; }}
QPushButton#iconBtn {{
    background: {PANEL2}; color: {TEXT}; border: 1px solid {BORDER};
    border-radius: 10px; padding: 5px 12px; font-size: 16px;
}}
QPushButton#iconBtn:hover {{ border: 1px solid {ACCENT}; }}
QPushButton#linkBtn {{
    background: transparent; border: none; color: {ACCENT_BRIGHT};
    padding: 4px 2px; font-size: 12px; text-align: left;
}}
QPushButton#linkBtn:hover {{ color: #8FE0B4; }}
QLineEdit {{
    background: {SIDEBAR_BG}; border: 1px solid {BORDER}; border-radius: 10px;
    padding: 9px 12px; color: {TEXT}; selection-background-color: {ACCENT};
    selection-color: {ON_ACCENT};
}}
QLineEdit:focus {{ border: 1px solid {ACCENT}; }}
QCheckBox {{ color: #C7D6CD; spacing: 8px; }}
QCheckBox::indicator {{ width: 16px; height: 16px; border-radius: 4px; border: 1px solid {BORDER}; background: {SIDEBAR_BG}; }}
QCheckBox::indicator:hover {{ border: 1px solid {ACCENT}; }}
QCheckBox::indicator:checked {{ background: {ACCENT}; border: 1px solid {ACCENT}; }}
QScrollArea {{ background: transparent; border: none; }}
QScrollBar:vertical {{ background: transparent; width: 8px; margin: 2px; }}
QScrollBar::handle:vertical {{ background: #2A4033; border-radius: 4px; min-height: 30px; }}
QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {{ height: 0; }}
QScrollBar::add-page:vertical, QScrollBar::sub-page:vertical {{ background: transparent; }}
QListWidget {{ background: transparent; border: none; outline: 0; }}
QListWidget::item {{ padding: 10px 10px; border-radius: 10px; color: {TEXT}; margin-bottom: 2px; }}
QListWidget::item:hover {{ background: {PANEL2}; }}
QListWidget::item:selected {{ background: rgba(76, 175, 122, 0.18); color: {TEXT}; }}
QTextBrowser {{ background: transparent; border: none; color: {TEXT}; }}
QToolTip {{ background: {PANEL2}; color: {TEXT}; border: 1px solid {BORDER}; padding: 4px; }}
"""


def make_logo_pixmap(size: int = 256) -> QPixmap:
    """Draw the Forest logo: rounded green tile with two trees."""
    pix = QPixmap(size, size)
    pix.fill(Qt.GlobalColor.transparent)
    p = QPainter(pix)
    p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
    s = float(size)
    # Background rounded square
    bg = QPainterPath()
    bg.addRoundedRect(QRectF(s * 0.04, s * 0.04, s * 0.92, s * 0.92), s * 0.22, s * 0.22)
    p.fillPath(bg, QColor("#123524"))
    # Soft hill
    hill = QPainterPath()
    hill.moveTo(s * 0.04, s * 0.86)
    hill.cubicTo(s * 0.25, s * 0.70, s * 0.65, s * 0.74, s * 0.96, s * 0.84)
    hill.lineTo(s * 0.96, s * 0.74)
    hill.lineTo(s * 0.96, s * 0.74)
    hill.closeSubpath()
    p.fillPath(hill, QColor("#1D5A3B"))

    def tree(cx: float, base: float, height: float, width: float, color: str):
        p.setPen(Qt.PenStyle.NoPen)
        # trunk
        p.setBrush(QColor("#C9A227"))
        tx = cx - width * 0.07
        p.drawRoundedRect(QRectF(tx, base - height * 0.16, width * 0.14, height * 0.18), s * 0.015, s * 0.015)
        # three tiers
        p.setBrush(QColor(color))
        tiers = [(0.00, 0.42, width), (0.26, 0.36, width * 0.78), (0.50, 0.30, width * 0.54)]
        for top_frac, tier_h, w in tiers:
            top_y = base - height + height * top_frac
            path = QPainterPath()
            path.moveTo(QPointF(cx, top_y))
            path.lineTo(QPointF(cx + w * 0.5, top_y + height * tier_h))
            path.lineTo(QPointF(cx - w * 0.5, top_y + height * tier_h))
            path.closeSubpath()
            p.fillPath(path, QColor(color))

    tree(s * 0.40, s * 0.84, s * 0.58, s * 0.42, "#5FC28D")
    tree(s * 0.66, s * 0.87, s * 0.42, s * 0.32, "#3E9E6A")
    p.end()
    return pix


def make_app_icon() -> QIcon:
    icon = QIcon()
    for sz in (32, 48, 64, 128, 256):
        icon.addPixmap(make_logo_pixmap(sz))
    return icon


def clear_layout(layout):
    while layout.count():
        item = layout.takeAt(0)
        widget = item.widget()
        if widget is not None:
            widget.deleteLater()
        child = item.layout()
        if child is not None:
            clear_layout(child)


def scroll_container() -> tuple[QScrollArea, QWidget, QVBoxLayout]:
    area = QScrollArea()
    area.setWidgetResizable(True)
    area.setHorizontalScrollBarPolicy(Qt.ScrollBarPolicy.ScrollBarAlwaysOff)
    area.setFrameShape(QFrame.Shape.NoFrame)
    inner = QWidget()
    inner.setStyleSheet("background: transparent;")
    layout = QVBoxLayout(inner)
    layout.setContentsMargins(0, 0, 6, 0)
    layout.setSpacing(10)
    area.setWidget(inner)
    return area, inner, layout


def empty_state_label(text: str) -> QLabel:
    label = QLabel(text)
    label.setObjectName("muted")
    label.setAlignment(Qt.AlignmentFlag.AlignCenter)
    label.setWordWrap(True)
    label.setMinimumHeight(220)
    return label


# ---------------------------------------------------------------------------
# Calendar grid (painted)
# ---------------------------------------------------------------------------


class CalendarGrid(QWidget):
    def __init__(self, window, on_select):
        super().__init__()
        self.window = window
        self.on_select = on_select
        self.year = date.today().year
        self.month = date.today().month
        self.selected = date.today()
        self.setMinimumHeight(500)
        self.setSizePolicy(QSizePolicy.Policy.Expanding, QSizePolicy.Policy.Expanding)
        self.setCursor(Qt.CursorShape.PointingHandCursor)

    def set_month(self, year: int, month: int):
        self.year = year
        self.month = month
        self.update()

    def set_selected(self, day: date):
        self.selected = day
        self.update()

    def _week_start_sunday(self) -> bool:
        return self.window.data.get("settings", {}).get("weekStart") == "sunday"

    def _grid_info(self):
        sunday_first = self._week_start_sunday()
        first = date(self.year, self.month, 1)
        offset = (first.weekday() + 1) % 7 if sunday_first else first.weekday()
        days_in_month = calendar.monthrange(self.year, self.month)[1]
        rows = max(5, (offset + days_in_month + 6) // 7)
        start_ord = first.toordinal() - offset
        return start_ord, rows, sunday_first

    def _cell_rect(self, col: int, row: int):
        header_h = 30.0
        w = self.width()
        h = self.height()
        col_w = w / 7.0
        row_h = (h - header_h) / 6.0 if h > 0 else 0
        rows = 6
        return QRectF(col * col_w + 3, header_h + row * row_h + 3, col_w - 6, row_h - 6), rows

    def mousePressEvent(self, event):
        if event.button() != Qt.MouseButton.LeftButton:
            return
        header_h = 30.0
        if event.position().y() < header_h:
            return
        col_w = self.width() / 7.0
        row_h = (self.height() - header_h) / 6.0
        col = int(event.position().x() // col_w)
        row = int((event.position().y() - header_h) // row_h)
        if not (0 <= col < 7 and 0 <= row < 6):
            return
        start_ord, rows, _ = self._grid_info()
        day = date.fromordinal(start_ord + row * 7 + col)
        if day.year == self.year and day.month == self.month:
            self.selected = day
            self.on_select(day)
            self.update()
        elif day.month != self.month:
            # Jump to that month and select the day.
            self.selected = day
            self.year, self.month = day.year, day.month
            self.on_select(day, jump=True)
            self.update()

    def paintEvent(self, event):
        p = QPainter(self)
        p.setRenderHint(QPainter.RenderHint.Antialiasing, True)
        w = float(self.width())
        h = float(self.height())
        header_h = 30.0
        col_w = w / 7.0
        row_h = (h - header_h) / 6.0
        lang = self.window.lang
        data = self.window.data
        today = date.today()
        start_ord, rows, sunday_first = self._grid_info()

        names = WEEKDAYS_SHORT_LT if lang == "lt" else WEEKDAYS_SHORT_EN
        if sunday_first:
            names = [names[6]] + names[:6]
        header_font = QFont(self.font())
        header_font.setPixelSize(11)
        header_font.setBold(True)
        p.setFont(header_font)
        for col in range(7):
            is_weekend = date.fromordinal(start_ord + col).isoweekday() >= 6
            p.setPen(QPen(QColor("#7C9184" if is_weekend else MUTED)))
            p.drawText(QRectF(col * col_w, 0, col_w, header_h - 6),
                       Qt.AlignmentFlag.AlignCenter, names[col])

        day_font = QFont(self.font())
        day_font.setPixelSize(13)
        chip_font = QFont(self.font())
        chip_font.setPixelSize(10)
        chip_font.setWeight(QFont.Weight.DemiBold)

        for row in range(6):
            for col in range(7):
                d = date.fromordinal(start_ord + row * 7 + col)
                cell = QRectF(col * col_w + 3, header_h + row * row_h + 3, col_w - 6, row_h - 6)
                in_month = d.month == self.month and d.year == self.year
                is_selected = d == self.selected
                is_today = d == today

                p.setPen(Qt.PenStyle.NoPen)
                if is_selected:
                    p.setBrush(QColor("#1E3A2C"))
                elif in_month:
                    p.setBrush(QColor(PANEL))
                else:
                    p.setBrush(QColor("#0E1511"))
                p.drawRoundedRect(cell, 11, 11)
                if is_today:
                    pen = QPen(QColor(ACCENT), 1.6)
                    p.setPen(pen)
                    p.setBrush(Qt.BrushStyle.NoBrush)
                    p.drawRoundedRect(cell.adjusted(0.8, 0.8, -0.8, -0.8), 11, 11)

                # Day number
                p.setFont(day_font)
                if not in_month:
                    p.setPen(QPen(QColor("#55675C")))
                elif is_selected:
                    p.setPen(QPen(QColor("#FFFFFF")))
                else:
                    p.setPen(QPen(QColor(TEXT)))
                num_rect = QRectF(cell.left() + 8, cell.top() + 4, 30, 20)
                p.drawText(num_rect, Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignVCenter, str(d.day))

                if not in_month:
                    continue

                events = events_on(data, d)
                tasks = tasks_on(data, d)
                if tasks:
                    p.setPen(Qt.PenStyle.NoPen)
                    p.setBrush(QColor(ACCENT))
                    p.drawEllipse(QPointF(cell.right() - 12, cell.top() + 14), 3, 3)

                if not events:
                    continue
                y0 = cell.top() + 26
                max_y = cell.bottom() - 4
                chip_h = 17.0
                gap = 2.0
                total = len(events)
                rows_fit = max(0, int((max_y - y0 + gap) // (chip_h + gap)))
                if rows_fit == 0:
                    continue
                more = 0
                if total > rows_fit:
                    shown = max(0, rows_fit - 1)
                    more = total - shown
                else:
                    shown = total
                p.setFont(chip_font)
                fm = QFontMetrics(chip_font)
                for idx in range(shown):
                    event, occ = events[idx]
                    color = QColor(event_color(event))
                    chip = QRectF(cell.left() + 6, y0 + idx * (chip_h + gap), cell.width() - 12, chip_h)
                    p.setPen(Qt.PenStyle.NoPen)
                    p.setBrush(color)
                    p.drawRoundedRect(chip, 5, 5)
                    label = event.get("title") or ""
                    text = fm.elidedText(label, Qt.TextElideMode.ElideRight, int(chip.width() - 8))
                    luminance = 0.299 * color.red() + 0.587 * color.green() + 0.114 * color.blue()
                    p.setPen(QPen(QColor("#0B120E" if luminance > 150 else "#FFFFFF")))
                    p.drawText(chip.adjusted(4, 0, -4, 0), Qt.AlignmentFlag.AlignVCenter | Qt.AlignmentFlag.AlignLeft, text)
                if more > 0:
                    more_rect = QRectF(cell.left() + 8, y0 + shown * (chip_h + gap), cell.width() - 16, 12)
                    p.setPen(QPen(QColor(MUTED)))
                    p.drawText(more_rect, Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignVCenter, f"+{more}")
        p.end()


# ---------------------------------------------------------------------------
# Calendar page
# ---------------------------------------------------------------------------


class CalendarPage(QWidget):
    def __init__(self, window):
        super().__init__()
        self.window = window
        today = date.today()
        self.selected = today
        self.view_year = today.year
        self.view_month = today.month

        root = QVBoxLayout(self)
        root.setContentsMargins(28, 22, 28, 22)
        root.setSpacing(14)

        header = QHBoxLayout()
        header.setSpacing(8)
        self.title = QLabel()
        self.title.setObjectName("pageTitle")
        header.addWidget(self.title)
        header.addStretch(1)
        self.prev_btn = QPushButton("‹")
        self.prev_btn.setObjectName("iconBtn")
        self.prev_btn.setToolTip("")
        self.prev_btn.setFixedWidth(42)
        self.today_btn = QPushButton()
        self.today_btn.setObjectName("ghost")
        self.next_btn = QPushButton("›")
        self.next_btn.setObjectName("iconBtn")
        self.next_btn.setFixedWidth(42)
        header.addWidget(self.prev_btn)
        header.addWidget(self.today_btn)
        header.addWidget(self.next_btn)
        root.addLayout(header)

        body = QHBoxLayout()
        body.setSpacing(16)

        grid_card = QFrame()
        grid_card.setObjectName("card")
        grid_layout = QVBoxLayout(grid_card)
        grid_layout.setContentsMargins(12, 12, 12, 12)
        self.grid = CalendarGrid(window, self._on_day_selected)
        grid_layout.addWidget(self.grid)
        body.addWidget(grid_card, 3)

        detail_card = QFrame()
        detail_card.setObjectName("card")
        detail_card.setMinimumWidth(300)
        detail_layout = QVBoxLayout(detail_card)
        detail_layout.setContentsMargins(18, 16, 10, 16)
        self.detail_area, _, self.detail_layout = scroll_container()
        detail_layout.addWidget(self.detail_area)
        body.addWidget(detail_card, 2)
        root.addLayout(body, 1)

        self.prev_btn.clicked.connect(lambda: self._shift_month(-1))
        self.next_btn.clicked.connect(lambda: self._shift_month(1))
        self.today_btn.clicked.connect(self._go_today)
        self.apply_language()

    def apply_language(self):
        lang = self.window.lang
        self.today_btn.setText(tr(lang, "today"))
        self._update_title()
        self.grid.update()
        self._refresh_details()

    def _update_title(self):
        self.title.setText(month_title(self.view_year, self.view_month, self.window.lang))

    def _shift_month(self, delta: int):
        index = self.view_year * 12 + (self.view_month - 1) + delta
        self.view_year, self.view_month = index // 12, index % 12 + 1
        self.grid.set_month(self.view_year, self.view_month)
        self._update_title()

    def _go_today(self):
        today = date.today()
        self.selected = today
        self.view_year, self.view_month = today.year, today.month
        self.grid.set_month(self.view_year, self.view_month)
        self.grid.set_selected(today)
        self._update_title()
        self._refresh_details()

    def _on_day_selected(self, day: date, jump: bool = False):
        self.selected = day
        if jump:
            self.view_year, self.view_month = day.year, day.month
            self.grid.set_month(self.view_year, self.view_month)
            self._update_title()
        self._refresh_details()

    def refresh_data(self):
        self.grid.update()
        self._refresh_details()

    def on_show(self):
        self.grid.update()
        self._refresh_details()

    def _refresh_details(self):
        clear_layout(self.detail_layout)
        lang = self.window.lang
        data = self.window.data
        day = self.selected

        heading = QLabel(day_heading(day, lang))
        heading.setWordWrap(True)
        heading.setStyleSheet("font-size: 18px; font-weight: 700;")
        self.detail_layout.addWidget(heading)

        if not data.get("syncedAt"):
            self.detail_layout.addWidget(empty_state_label(tr(lang, "empty_hint")))
            self.detail_layout.addStretch(1)
            return

        events = events_on(data, day)
        if not events:
            none = QLabel(tr(lang, "no_events"))
            none.setObjectName("muted")
            none.setWordWrap(True)
            self.detail_layout.addWidget(none)
        for event, occ in events:
            card = QFrame()
            color = event_color(event)
            card.setStyleSheet(f"QFrame {{ background: {PANEL2}; border: none; border-radius: 10px; }}")
            hbox = QHBoxLayout(card)
            hbox.setContentsMargins(0, 0, 12, 0)
            hbox.setSpacing(11)
            bar = QFrame()
            bar.setFixedWidth(4)
            bar.setStyleSheet(f"background: {color}; border: none; border-radius: 2px;")
            hbox.addWidget(bar)
            box = QVBoxLayout()
            box.setContentsMargins(0, 10, 0, 10)
            box.setSpacing(3)
            title = QLabel(html.escape(event.get("title") or "—"))
            title.setWordWrap(True)
            title.setStyleSheet("font-size: 14px; font-weight: 600; background: transparent;")
            box.addWidget(title)
            time_text = event_time_label(event, occ, lang)
            repeat = repeat_label(lang, event.get("repeatRule", "none"))
            meta = " · ".join([p for p in (time_text, repeat) if p])
            if meta:
                meta_label = QLabel(meta)
                meta_label.setWordWrap(True)
                meta_label.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent;")
                box.addWidget(meta_label)
            note = (event.get("note") or "").strip()
            if note:
                note_label = QLabel(html.escape(note))
                note_label.setWordWrap(True)
                note_label.setStyleSheet(f"color: #C7D6CD; font-size: 12px; background: transparent;")
                box.addWidget(note_label)
            hbox.addLayout(box, 1)
            self.detail_layout.addWidget(card)

        tasks = tasks_on(data, day)
        section = QLabel(tr(lang, "tasks_due"))
        section.setStyleSheet(f"color: {MUTED}; font-size: 12px; font-weight: 600; margin-top: 8px; background: transparent;")
        self.detail_layout.addWidget(section)
        if not tasks:
            none = QLabel(tr(lang, "no_tasks_day"))
            none.setObjectName("muted")
            none.setWordWrap(True)
            self.detail_layout.addWidget(none)
        for task in tasks:
            row = QFrame()
            row.setStyleSheet(f"QFrame {{ background: {PANEL2}; border: none; border-radius: 10px; }}")
            hbox = QHBoxLayout(row)
            hbox.setContentsMargins(12, 8, 12, 8)
            hbox.setSpacing(8)
            mark = QLabel("✓" if task.get("done") else "○")
            mark.setStyleSheet(f"color: {ACCENT if task.get('done') else MUTED}; font-size: 14px; background: transparent;")
            mark.setFixedWidth(18)
            hbox.addWidget(mark, 0, Qt.AlignmentFlag.AlignTop)
            text_col = QVBoxLayout()
            text_col.setSpacing(2)
            title_html = html.escape(task.get("title") or "—")
            title = QLabel(f"<s>{title_html}</s>" if task.get("done") else title_html)
            title.setWordWrap(True)
            title.setStyleSheet(
                f"font-size: 13px; background: transparent; color: {MUTED if task.get('done') else TEXT};"
            )
            text_col.addWidget(title)
            meta_parts = []
            if task.get("dueTime"):
                meta_parts.append(task["dueTime"])
            if task.get("tag"):
                meta_parts.append("#" + task["tag"])
            if meta_parts:
                meta_label = QLabel(" · ".join(meta_parts))
                meta_label.setStyleSheet(f"color: {MUTED}; font-size: 11px; background: transparent;")
                text_col.addWidget(meta_label)
            hbox.addLayout(text_col, 1)
            self.detail_layout.addWidget(row)

        self.detail_layout.addStretch(1)


# ---------------------------------------------------------------------------
# To-dos page
# ---------------------------------------------------------------------------


class TodosPage(QWidget):
    def __init__(self, window):
        super().__init__()
        self.window = window
        root = QVBoxLayout(self)
        root.setContentsMargins(28, 22, 28, 22)
        root.setSpacing(6)

        top = QHBoxLayout()
        titles = QVBoxLayout()
        titles.setSpacing(2)
        self.title = QLabel()
        self.title.setObjectName("pageTitle")
        self.subtitle = QLabel()
        self.subtitle.setObjectName("pageSubtitle")
        titles.addWidget(self.title)
        titles.addWidget(self.subtitle)
        top.addLayout(titles, 1)
        self.show_done = QCheckBox()
        self.show_done.toggled.connect(lambda _: self._refresh_list())
        top.addWidget(self.show_done, 0, Qt.AlignmentFlag.AlignBottom)
        root.addLayout(top)
        root.addSpacing(10)

        card = QFrame()
        card.setObjectName("card")
        card_layout = QVBoxLayout(card)
        card_layout.setContentsMargins(14, 14, 8, 14)
        self.area, _, self.list_layout = scroll_container()
        card_layout.addWidget(self.area)
        root.addWidget(card, 1)
        self.apply_language()

    def apply_language(self):
        lang = self.window.lang
        self.title.setText(tr(lang, "todos_title"))
        self.subtitle.setText(tr(lang, "todos_subtitle"))
        self.show_done.setText(tr(lang, "show_done"))
        self._refresh_list()

    def refresh_data(self):
        self._refresh_list()

    def on_show(self):
        self._refresh_list()

    def _add_section(self, text: str):
        label = QLabel(text)
        label.setObjectName("sectionLabel")
        label.setStyleSheet(f"color: {MUTED}; font-size: 12px; font-weight: 600; padding: 6px 4px 0 4px; background: transparent;")
        self.list_layout.addWidget(label)

    def _task_row(self, task: dict):
        lang = self.window.lang
        row = QFrame()
        row.setObjectName("row")
        hbox = QHBoxLayout(row)
        hbox.setContentsMargins(12, 10, 12, 10)
        hbox.setSpacing(10)
        done = bool(task.get("done"))
        mark = QLabel("✓" if done else "○")
        mark.setStyleSheet(
            f"color: {ACCENT if done else MUTED}; font-size: 16px; font-weight: 700; background: transparent; border: none;"
        )
        mark.setFixedWidth(20)
        hbox.addWidget(mark, 0, Qt.AlignmentFlag.AlignTop)

        col = QVBoxLayout()
        col.setSpacing(3)
        title_html = html.escape(task.get("title") or "—")
        title = QLabel(f"<s>{title_html}</s>" if done else title_html)
        title.setWordWrap(True)
        title.setStyleSheet(
            f"font-size: 14px; font-weight: 600; background: transparent; border: none; "
            f"color: {MUTED if done else TEXT};"
        )
        col.addWidget(title)

        meta = []
        due = task.get("dueDate")
        if due:
            try:
                d = date.fromisoformat(due)
                meta.append(short_date(d, lang))
            except ValueError:
                meta.append(due)
        if task.get("dueTime"):
            meta.append(task["dueTime"])
        repeat = repeat_label(lang, task.get("repeatRule", "none"))
        if repeat:
            meta.append(repeat)
        if meta:
            meta_label = QLabel(" · ".join(meta))
            meta_label.setWordWrap(True)
            meta_label.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent; border: none;")
            col.addWidget(meta_label)
        note = (task.get("note") or "").strip()
        if note:
            note_label = QLabel(html.escape(note))
            note_label.setWordWrap(True)
            note_label.setStyleSheet(
                f"color: #C7D6CD; font-size: 12px; background: transparent; border: none;"
            )
            col.addWidget(note_label)
        hbox.addLayout(col, 1)

        tag = (task.get("tag") or "").strip()
        if tag:
            chip = QLabel("#" + tag)
            chip.setStyleSheet(
                f"background: {PANEL2}; color: {ACCENT_BRIGHT}; border: none; border-radius: 8px; "
                "padding: 2px 8px; font-size: 11px;"
            )
            chip.setSizePolicy(QSizePolicy.Policy.Maximum, QSizePolicy.Policy.Fixed)
            hbox.addWidget(chip, 0, Qt.AlignmentFlag.AlignTop)
        self.list_layout.addWidget(row)

    def _refresh_list(self):
        clear_layout(self.list_layout)
        lang = self.window.lang
        data = self.window.data
        tasks = data.get("tasks", [])
        if not data.get("syncedAt"):
            self.list_layout.addWidget(empty_state_label(tr(lang, "empty_hint")))
            self.list_layout.addStretch(1)
            return
        if not tasks:
            self.list_layout.addWidget(empty_state_label(tr(lang, "no_todos")))
            self.list_layout.addStretch(1)
            return

        today = date.today()
        today_iso = today.isoformat()
        overdue, due_today, upcoming, no_date, done = [], [], [], [], []
        for task in tasks:
            if task.get("done"):
                done.append(task)
                continue
            due = task.get("dueDate")
            if not due:
                no_date.append(task)
                continue
            if due < today_iso:
                overdue.append(task)
            elif due == today_iso:
                due_today.append(task)
            else:
                upcoming.append(task)

        def when_key(task):
            return ((task.get("dueDate") or "9999-99-99"), task.get("dueTime") or "99:99", task.get("title", "").lower())

        overdue.sort(key=when_key)
        due_today.sort(key=when_key)
        upcoming.sort(key=when_key)
        no_date.sort(key=lambda t: t.get("title", "").lower())
        done.sort(key=lambda t: (-(t.get("completedAt") or t.get("updatedAt") or 0), t.get("title", "").lower()))

        for label_key, group in (
            ("section_overdue", overdue),
            ("section_today", due_today),
            ("section_upcoming", upcoming),
            ("section_no_date", no_date),
        ):
            if group:
                self._add_section(tr(lang, label_key))
                for task in group:
                    self._task_row(task)
        if self.show_done.isChecked() and done:
            self._add_section(tr(lang, "section_done"))
            for task in done:
                self._task_row(task)
        if not (overdue or due_today or upcoming or no_date or (self.show_done.isChecked() and done)):
            self.list_layout.addWidget(empty_state_label(tr(lang, "no_todos")))
        self.list_layout.addStretch(1)


# ---------------------------------------------------------------------------
# Notes page
# ---------------------------------------------------------------------------


def markdown_lite(body: str) -> str:
    """Small safe Markdown preview: headings, lists, checkboxes, bold, code."""
    text = html.escape(body or "")
    out = []
    for line in text.splitlines():
        stripped = line.strip()
        if not stripped:
            out.append("<div style='height:8px'></div>")
            continue
        if stripped.startswith("# "):
            line_html = "<b style='font-size:18px'>" + stripped[2:] + "</b>"
        elif stripped.startswith("## "):
            line_html = "<b style='font-size:16px'>" + stripped[3:] + "</b>"
        elif stripped.startswith("### "):
            line_html = "<b style='font-size:14px'>" + stripped[4:] + "</b>"
        elif stripped.startswith("- [ ] ") or stripped.startswith("* [ ] "):
            line_html = "☐ " + stripped[6:]
        elif stripped.lower().startswith("- [x] ") or stripped.lower().startswith("* [x] "):
            line_html = "☑ " + stripped[6:]
        elif stripped.startswith("- ") or stripped.startswith("* "):
            line_html = "• " + stripped[2:]
        elif stripped.startswith("> "):
            line_html = f"<span style='color:{MUTED}'>│ {stripped[2:]}</span>"
        else:
            line_html = stripped
        line_html = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", line_html)
        line_html = re.sub(
            r"`([^`]+)`",
            r"<code style='background:#16231C;padding:1px 4px;border-radius:4px;font-family:monospace'>\1</code>",
            line_html,
        )
        out.append("<div style='line-height:150%'>" + line_html + "</div>")
    return "".join(out) or f"<span style='color:{MUTED}'>—</span>"


class NotesPage(QWidget):
    def __init__(self, window):
        super().__init__()
        self.window = window
        self.selected_id = None

        root = QVBoxLayout(self)
        root.setContentsMargins(28, 22, 28, 22)
        root.setSpacing(6)
        self.title = QLabel()
        self.title.setObjectName("pageTitle")
        self.subtitle = QLabel()
        self.subtitle.setObjectName("pageSubtitle")
        root.addWidget(self.title)
        root.addWidget(self.subtitle)
        root.addSpacing(10)

        body = QHBoxLayout()
        body.setSpacing(16)

        list_card = QFrame()
        list_card.setObjectName("card")
        list_card.setFixedWidth(310)
        list_layout = QVBoxLayout(list_card)
        list_layout.setContentsMargins(12, 12, 12, 12)
        list_layout.setSpacing(8)
        self.search = QLineEdit()
        self.search.textChanged.connect(lambda _: self._refresh_list())
        list_layout.addWidget(self.search)
        self.list = QListWidget()
        self.list.setSelectionMode(QListWidget.SelectionMode.SingleSelection)
        self.list.setVerticalScrollMode(QListWidget.ScrollMode.ScrollPerPixel)
        self.list.currentItemChanged.connect(self._on_item_changed)
        list_layout.addWidget(self.list, 1)
        body.addWidget(list_card, 0)

        view_card = QFrame()
        view_card.setObjectName("card")
        view_layout = QVBoxLayout(view_card)
        view_layout.setContentsMargins(22, 18, 16, 18)
        self.viewer = QTextBrowser()
        self.viewer.setOpenExternalLinks(False)
        self.viewer.setOpenLinks(False)
        self.viewer.setStyleSheet("QTextBrowser { background: transparent; border: none; }")
        view_layout.addWidget(self.viewer)
        body.addWidget(view_card, 1)
        root.addLayout(body, 1)
        self.apply_language()

    def apply_language(self):
        lang = self.window.lang
        self.title.setText(tr(lang, "notes_title"))
        self.subtitle.setText(tr(lang, "notes_subtitle"))
        self.search.setPlaceholderText(tr(lang, "search_notes"))
        self._refresh_list()

    def refresh_data(self):
        self._refresh_list()

    def on_show(self):
        self._refresh_list()

    def _filtered_notes(self):
        query = self.search.text().strip().lower()
        notes = list(self.window.data.get("notes", []))
        notes.sort(key=lambda n: (0 if n.get("pinned") else 1, -(n.get("updatedAt") or 0), (n.get("title") or "").lower()))
        if not query:
            return notes
        result = []
        for note in notes:
            haystack = " ".join([note.get("title", ""), note.get("body", ""), note.get("tag", "")]).lower()
            if query in haystack:
                result.append(note)
        return result

    def _refresh_list(self):
        lang = self.window.lang
        data = self.window.data
        self.list.blockSignals(True)
        self.list.clear()
        if not data.get("syncedAt"):
            self.list.blockSignals(False)
            self.selected_id = None
            self._show_note(None)
            return
        notes = self._filtered_notes()
        if not notes:
            self.list.blockSignals(False)
            self.selected_id = None
            self._show_note(
                None,
                no_notes=not data.get("notes"),
                no_matches=bool(self.search.text().strip()),
            )
            return
        selected_row = 0
        for row, note in enumerate(notes):
            title = note.get("title") or ("(Be pavadinimo)" if lang == "lt" else "(Untitled)")
            updated = format_timestamp(note.get("updatedAt"), lang)
            pin = "★ " if note.get("pinned") else ""
            item = QListWidgetItem(pin + title + ("\n" + updated if updated else ""))
            item.setData(Qt.ItemDataRole.UserRole, note["id"])
            item.setSizeHint(QSize(262, 56))
            self.list.addItem(item)
            if note["id"] == self.selected_id:
                selected_row = row
        if self.selected_id is None and notes:
            self.selected_id = notes[0]["id"]
        self.list.setCurrentRow(selected_row)
        self.list.blockSignals(False)
        current = next((n for n in notes if n["id"] == self.selected_id), notes[0])
        self.selected_id = current["id"]
        self._show_note(current)

    def _on_item_changed(self, current, previous):
        if current is None:
            return
        self.selected_id = current.data(Qt.ItemDataRole.UserRole)
        notes = self._filtered_notes()
        note = next((n for n in notes if n["id"] == self.selected_id), None)
        self._show_note(note)

    def _show_note(self, note, no_notes: bool = False, no_matches: bool = False):
        lang = self.window.lang
        if note is None:
            if not self.window.data.get("syncedAt"):
                text = tr(lang, "empty_hint")
            elif no_matches:
                text = tr(lang, "no_matches")
            elif no_notes:
                text = tr(lang, "no_notes")
            else:
                text = tr(lang, "pick_note")
            self.viewer.setHtml(
                f"<div style='color:{MUTED}; font-size:14px; margin-top:24px'>{html.escape(text).replace(chr(10), '<br>')}</div>"
            )
            return
        title = html.escape(note.get("title") or ("(Be pavadinimo)" if lang == "lt" else "(Untitled)"))
        meta = []
        if note.get("pinned"):
            meta.append("★ " + tr(lang, "pinned"))
        updated = format_timestamp(note.get("updatedAt"), lang)
        if updated:
            meta.append(f"{tr(lang, 'updated')}: {updated}")
        if note.get("tag"):
            meta.append("#" + html.escape(note["tag"]))
        meta_html = " · ".join(meta)
        body_html = markdown_lite(note.get("body", ""))
        page = (
            f"<div style='color:{TEXT}; font-family:sans-serif'>"
            f"<div style='font-size:22px; font-weight:700'>{title}</div>"
            f"<div style='color:{MUTED}; font-size:12px; margin-top:4px'>{meta_html}</div>"
            f"<div style='border-top:1px solid {BORDER}; margin-top:14px; margin-bottom:12px'></div>"
            f"<div style='font-size:14px; color:{TEXT}'>{body_html}</div>"
            f"</div>"
        )
        self.viewer.setHtml(page)


# ---------------------------------------------------------------------------
# Sync page
# ---------------------------------------------------------------------------


class SyncPage(QWidget):
    def __init__(self, window):
        super().__init__()
        self.window = window
        self._flash_buttons = {}

        root = QVBoxLayout(self)
        root.setContentsMargins(28, 22, 28, 22)
        root.setSpacing(6)
        self.title = QLabel()
        self.title.setObjectName("pageTitle")
        self.subtitle = QLabel()
        self.subtitle.setObjectName("pageSubtitle")
        self.subtitle.setWordWrap(True)
        root.addWidget(self.title)
        root.addWidget(self.subtitle)
        root.addSpacing(10)

        body = QHBoxLayout()
        body.setSpacing(16)
        body.setAlignment(Qt.AlignmentFlag.AlignTop)

        # Left: steps + last sync
        left = QFrame()
        left.setObjectName("card")
        left_layout = QVBoxLayout(left)
        left_layout.setContentsMargins(20, 18, 20, 18)
        left_layout.setSpacing(12)

        self.step_widgets = []
        for _ in range(3):
            step = QFrame()
            step.setObjectName("stepRow")
            sbox = QVBoxLayout(step)
            sbox.setContentsMargins(14, 10, 14, 10)
            sbox.setSpacing(2)
            st = QLabel()
            st.setStyleSheet("font-size: 13px; font-weight: 700; background: transparent; border: none;")
            sx = QLabel()
            sx.setWordWrap(True)
            sx.setStyleSheet(f"color: #C7D6CD; font-size: 12px; background: transparent; border: none;")
            sbox.addWidget(st)
            sbox.addWidget(sx)
            left_layout.addWidget(step)
            self.step_widgets.append((st, sx))

        left_layout.addSpacing(4)
        last_heading = QLabel()
        last_heading.setStyleSheet(f"color: {MUTED}; font-size: 12px; font-weight: 600; background: transparent;")
        left_layout.addWidget(last_heading)
        self.last_sync_label = QLabel()
        self.last_sync_label.setWordWrap(True)
        self.last_sync_label.setStyleSheet("font-size: 15px; font-weight: 600; background: transparent;")
        left_layout.addWidget(self.last_sync_label)
        self.counts_label = QLabel()
        self.counts_label.setWordWrap(True)
        self.counts_label.setStyleSheet(f"color: #C7D6CD; font-size: 13px; background: transparent;")
        left_layout.addWidget(self.counts_label)
        self.totals_label = QLabel()
        self.totals_label.setWordWrap(True)
        self.totals_label.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent;")
        left_layout.addWidget(self.totals_label)
        self.new_code_info = QLabel()
        self.new_code_info.setObjectName("okLabel")
        self.new_code_info.setWordWrap(True)
        self.new_code_info.setStyleSheet(f"color: {ACCENT_BRIGHT}; font-size: 12px; background: transparent;")
        self.new_code_info.hide()
        left_layout.addWidget(self.new_code_info)
        left_layout.addStretch(1)
        body.addWidget(left, 3)

        # Right: address + code
        right = QFrame()
        right.setObjectName("card")
        right_layout = QVBoxLayout(right)
        right_layout.setContentsMargins(20, 18, 20, 18)
        right_layout.setSpacing(8)

        self.addr_label = QLabel()
        self.addr_label.setStyleSheet(f"color: {MUTED}; font-size: 12px; font-weight: 600; background: transparent;")
        right_layout.addWidget(self.addr_label)
        addr_row = QHBoxLayout()
        addr_row.setSpacing(8)
        self.addr_edit = QLineEdit()
        self.addr_edit.setReadOnly(True)
        self.addr_edit.setCursorPosition(0)
        self.addr_edit.setStyleSheet(
            "QLineEdit { font-family: monospace; font-size: 13px; background: #0B120E; border: 1px solid %s; "
            "border-radius: 10px; padding: 10px 10px; color: %s; }" % (BORDER, TEXT)
        )
        addr_row.addWidget(self.addr_edit, 1)
        self.copy_addr_btn = QPushButton()
        self.copy_addr_btn.setObjectName("ghost")
        self.copy_addr_btn.clicked.connect(lambda: self._copy(self.addr_edit.text(), "copy_addr"))
        addr_row.addWidget(self.copy_addr_btn)
        right_layout.addLayout(addr_row)

        right_layout.addSpacing(10)
        self.code_label = QLabel()
        self.code_label.setStyleSheet(f"color: {MUTED}; font-size: 12px; font-weight: 600; background: transparent;")
        right_layout.addWidget(self.code_label)
        self.code_value = QLabel("000000")
        self.code_value.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.code_value.setTextInteractionFlags(Qt.TextInteractionFlag.TextSelectableByMouse)
        self.code_value.setStyleSheet(
            f"font-family: monospace; font-size: 40px; font-weight: 700; letter-spacing: 10px; "
            f"color: {ACCENT_BRIGHT}; background: #0B120E; border: 1px solid {BORDER}; border-radius: 12px; "
            "padding: 12px 6px 12px 16px;"
        )
        right_layout.addWidget(self.code_value)
        code_buttons = QHBoxLayout()
        code_buttons.setSpacing(8)
        self.copy_code_btn = QPushButton()
        self.copy_code_btn.setObjectName("ghost")
        self.copy_code_btn.clicked.connect(lambda: self._copy(self.code_value.text(), "copy_code"))
        self.new_code_btn = QPushButton()
        self.new_code_btn.setObjectName("ghost")
        self.new_code_btn.clicked.connect(self._new_code)
        code_buttons.addWidget(self.copy_code_btn, 1)
        code_buttons.addWidget(self.new_code_btn, 1)
        right_layout.addLayout(code_buttons)

        right_layout.addSpacing(10)
        self.server_status = QLabel()
        self.server_status.setWordWrap(True)
        self.server_status.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent;")
        right_layout.addWidget(self.server_status)
        self.note = QLabel()
        self.note.setWordWrap(True)
        self.note.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent;")
        right_layout.addWidget(self.note)
        right_layout.addStretch(1)
        body.addWidget(right, 2)

        root.addLayout(body, 0)
        root.addStretch(1)

        self.step_heading = last_heading
        self._address_refresh_timer = QTimer(self)
        self._address_refresh_timer.timeout.connect(self._rebuild_address)
        self._address_refresh_timer.start(5000)
        self.apply_language()

    def apply_language(self):
        lang = self.window.lang
        self.title.setText(tr(lang, "sync_title"))
        self.subtitle.setText(tr(lang, "sync_subtitle"))
        keys = [("step1_title", "step1_text"), ("step2_title", "step2_text"), ("step3_title", "step3_text")]
        for (st, sx), (title_key, text_key) in zip(self.step_widgets, keys):
            st.setText(tr(lang, title_key))
            sx.setText(tr(lang, text_key))
        self.step_heading.setText(tr(lang, "last_sync"))
        self.addr_label.setText(tr(lang, "sync_address"))
        self.code_label.setText(tr(lang, "sync_code"))
        self.note.setText(tr(lang, "sync_note"))
        self.copy_addr_btn.setText(tr(lang, "copy"))
        self.copy_code_btn.setText(tr(lang, "copy"))
        self.new_code_btn.setText(tr(lang, "new_code"))
        self.new_code_info.setText(tr(lang, "new_code_done"))
        self.refresh_state()

    def refresh_data(self):
        self.refresh_state()

    def on_show(self):
        self.refresh_state()

    def _rebuild_address(self):
        text = self.window.current_address()
        if self.addr_edit.text() != text:
            self.addr_edit.setText(text)
            self.addr_edit.setCursorPosition(0)

    def refresh_state(self):
        lang = self.window.lang
        self._rebuild_address()
        self.code_value.setText(self.window.store.load_config().get("code", ""))
        data = self.window.data
        synced_at = data.get("syncedAt")
        if synced_at:
            self.last_sync_label.setText(format_timestamp(synced_at, lang))
            self.counts_label.setText(tr(
                lang, "sync_counts",
                events=len(data.get("events", [])),
                tasks=len(data.get("tasks", [])),
                notes=len(data.get("notes", [])),
            ))
            self.totals_label.setText(tr(
                lang, "sync_totals",
                events=len(data.get("events", [])),
                tasks=len(data.get("tasks", [])),
                notes=len(data.get("notes", [])),
            ))
        else:
            self.last_sync_label.setText(tr(lang, "never_synced"))
            self.counts_label.setText("")
            self.totals_label.setText("")
        server = self.window.server
        if server is not None and server.httpd is not None:
            self.server_status.setText(tr(lang, "listening", port=server.port))
            self.server_status.setStyleSheet(f"color: {MUTED}; font-size: 12px; background: transparent;")
        elif server is not None:
            self.server_status.setText(tr(lang, "server_failed", error=server.error or ""))
            self.server_status.setStyleSheet(f"color: {ERROR}; font-size: 12px; background: transparent;")

    def _copy(self, text: str, key: str):
        QApplication.clipboard().setText(text)
        button = self.copy_addr_btn if key == "copy_addr" else self.copy_code_btn
        button.setText(tr(self.window.lang, "copied"))
        QTimer.singleShot(1500, lambda: self._restore_copy_button(button))

    def _restore_copy_button(self, button):
        try:
            if button is self.copy_addr_btn or button is self.copy_code_btn:
                button.setText(tr(self.window.lang, "copy"))
        except RuntimeError:
            pass

    def _new_code(self):
        code = new_pairing_code()
        self.window.store.update_config(code=code)
        self.code_value.setText(code)
        self.new_code_info.show()
        QTimer.singleShot(4000, self.new_code_info.hide)


# ---------------------------------------------------------------------------
# Sidebar and window
# ---------------------------------------------------------------------------


class Sidebar(QFrame):
    def __init__(self, window):
        super().__init__()
        self.window = window
        self.setObjectName("sidebar")
        self.setFixedWidth(212)
        layout = QVBoxLayout(self)
        layout.setContentsMargins(16, 20, 16, 16)
        layout.setSpacing(6)

        header = QHBoxLayout()
        header.setSpacing(10)
        logo = QLabel()
        logo.setPixmap(make_logo_pixmap(40))
        logo.setFixedSize(40, 40)
        logo.setStyleSheet("background: transparent;")
        header.addWidget(logo)
        titles = QVBoxLayout()
        titles.setSpacing(0)
        brand = QLabel(APP_NAME)
        brand.setObjectName("brand")
        brand.setStyleSheet("background: transparent;")
        self.subtitle = QLabel()
        self.subtitle.setObjectName("subtitle")
        self.subtitle.setStyleSheet("background: transparent;")
        titles.addWidget(brand)
        titles.addWidget(self.subtitle)
        header.addLayout(titles, 1)
        layout.addLayout(header)
        layout.addSpacing(18)

        self.buttons = []
        self.group = QButtonGroup(self)
        self.group.setExclusive(True)
        for i in range(4):
            btn = QPushButton()
            btn.setObjectName("nav")
            btn.setCheckable(True)
            btn.setCursor(Qt.CursorShape.PointingHandCursor)
            self.group.addButton(btn, i)
            layout.addWidget(btn)
            self.buttons.append(btn)
        self.group.idClicked.connect(window.show_page)
        self.buttons[0].setChecked(True)

        layout.addStretch(1)
        self.update_link = QLabel()
        self.update_link.setTextFormat(Qt.TextFormat.RichText)
        self.update_link.setOpenExternalLinks(True)
        self.update_link.setWordWrap(True)
        self.update_link.setStyleSheet("background: transparent;")
        self.update_link.hide()
        layout.addWidget(self.update_link)
        self.server_label = QLabel()
        self.server_label.setWordWrap(True)
        self.server_label.setStyleSheet(f"color: {MUTED}; font-size: 11px; background: transparent;")
        layout.addWidget(self.server_label)
        layout.addSpacing(6)
        self.lang_btn = QPushButton()
        self.lang_btn.setObjectName("ghost")
        self.lang_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.lang_btn.clicked.connect(window.toggle_language)
        layout.addWidget(self.lang_btn)

    def apply_language(self):
        lang = self.window.lang
        self.subtitle.setText(tr(lang, "app_subtitle"))
        for btn, key in zip(self.buttons, ("nav_calendar", "nav_todos", "nav_notes", "nav_sync")):
            btn.setText("   " + tr(lang, key))
        self.lang_btn.setText(tr(lang, "language_switch"))
        self.refresh_update()
        self.refresh_server()
        self.group.idClicked.emit(self.group.checkedId()) if self.group.checkedId() >= 0 else None

    def refresh_update(self):
        info = self.window.update_info
        if not info:
            self.update_link.hide()
            self.update_link.clear()
            return
        lang = self.window.lang
        text = html.escape(tr(lang, "update_available", version=info["version"]))
        url = html.escape(info["url"], quote=True)
        self.update_link.setText(
            f'<a href="{url}" style="color: {ACCENT_BRIGHT}; font-size: 12px; text-decoration: none;">{text}</a>'
        )
        self.update_link.setToolTip(tr(lang, "update_open"))
        self.update_link.show()

    def refresh_server(self):
        lang = self.window.lang
        server = self.window.server
        if server is not None and server.httpd is not None:
            self.server_label.setText("● " + tr(lang, "listening", port=server.port))
            self.server_label.setStyleSheet(f"color: {ACCENT}; font-size: 11px; background: transparent;")
        else:
            self.server_label.setText("● " + (server.error if server is not None and server.error else ""))
            self.server_label.setStyleSheet(f"color: {ERROR}; font-size: 11px; background: transparent;")


class Bridge(QObject):
    synced = Signal(dict)
    update_available = Signal(dict)


class ForestWindow(QMainWindow):
    def __init__(self, store: Store, server: SyncServer | None = None, lang: str | None = None):
        super().__init__()
        self.store = store
        self.config = store.load_config()
        self.data = store.load_snapshot() or store.empty_snapshot()
        self.lang = lang or self.config.get("language") or self._language_from_data()
        self.update_info = None
        self.bridge = Bridge(self)
        self.bridge.synced.connect(self._on_synced)
        self.bridge.update_available.connect(self._on_update_available)

        self.server = server
        if self.server is None:
            self.server = SyncServer(store, on_sync=self.bridge.synced.emit)
        else:
            self.server.on_sync = self.bridge.synced.emit
        if self.server.httpd is None:
            try:
                self.server.start()
            except OSError as exc:
                self.server.error = str(exc)

        self.setWindowTitle(APP_NAME)
        self.setWindowIcon(make_app_icon())
        self.resize(1220, 800)
        self.setMinimumSize(1020, 700)

        root = QWidget()
        root.setObjectName("root")
        self.setCentralWidget(root)
        layout = QHBoxLayout(root)
        layout.setContentsMargins(0, 0, 0, 0)
        layout.setSpacing(0)

        self.sidebar = Sidebar(self)
        layout.addWidget(self.sidebar)

        self.stack = QStackedWidget()
        layout.addWidget(self.stack, 1)
        self.calendar_page = CalendarPage(self)
        self.todos_page = TodosPage(self)
        self.notes_page = NotesPage(self)
        self.sync_page = SyncPage(self)
        self.pages = [self.calendar_page, self.todos_page, self.notes_page, self.sync_page]
        for page in self.pages:
            self.stack.addWidget(page)
        self.stack.setCurrentIndex(0)
        self.sidebar.apply_language()
        self.apply_window_icon()
        self.start_update_check()

    def start_update_check(self):
        threading.Thread(target=self._check_update, daemon=True).start()

    def _check_update(self):
        info = check_for_update()
        if info:
            try:
                self.bridge.update_available.emit(info)
            except RuntimeError:
                pass

    def _on_update_available(self, info: dict):
        self.update_info = info
        self.sidebar.refresh_update()

    def _language_from_data(self) -> str:
        lang = self.data.get("settings", {}).get("language", "system")
        return "lt" if lang == "lt" else "en"

    def apply_window_icon(self):
        self.setWindowIcon(make_app_icon())

    def current_address(self) -> str:
        if self.server is not None and self.server.httpd is not None:
            addresses = self.server.addresses()
            if addresses:
                return addresses[0]
            return f"http://127.0.0.1:{self.server.port}"
        return ""

    def show_page(self, index: int):
        if not (0 <= index < len(self.pages)):
            return
        self.stack.setCurrentIndex(index)
        self.pages[index].on_show()
        if self.sidebar.buttons[index].isChecked() is False:
            self.sidebar.buttons[index].setChecked(True)

    def toggle_language(self):
        new_lang = "lt" if self.lang == "en" else "en"
        self.lang = new_lang
        self.config = self.store.update_config(language=new_lang)
        self.sidebar.apply_language()
        for page in self.pages:
            page.apply_language()
        self.sync_page.refresh_state()

    def _on_synced(self, data: dict):
        self.data = data
        settings_lang = data.get("settings", {}).get("language", "system")
        # Follow the phone language until the user picks one in the PC app.
        if not self.config.get("language") and settings_lang in ("en", "lt") and settings_lang != self.lang:
            self.lang = settings_lang
            self.sidebar.apply_language()
            for page in self.pages:
                page.apply_language()
        for page in self.pages:
            page.refresh_data()
        self.sidebar.refresh_server()

    def closeEvent(self, event):
        if self.server is not None:
            self.server.stop()
        super().closeEvent(event)


def run_gui(store: Store | None = None) -> int:
    app = QApplication.instance() or QApplication([])
    app.setApplicationName(APP_NAME)
    app.setApplicationDisplayName(APP_NAME)
    app.setDesktopFileName("forest-pc")
    app.setStyle("Fusion")
    app.setStyleSheet(STYLE_SHEET)
    app.setWindowIcon(make_app_icon())
    if store is None:
        store = Store()
    window = ForestWindow(store)
    window.show()
    return app.exec()
