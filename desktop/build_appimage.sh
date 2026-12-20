#!/usr/bin/env bash
# Builds dist/Forest-<version>-x86_64.AppImage with a bundled Python and PySide6.
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT="$PWD"
WORK="${FOREST_BUILD_DIR:-/tmp/forest-linux-build}"
APPDIR="$WORK/Forest.AppDir"
PY_RUNTIME="$WORK/python"
TOOL="$WORK/appimagetool.AppImage"
PBS_URL="https://github.com/astral-sh/python-build-standalone/releases/download/20261215/cpython-3.12.16%2B20261215-x86_64-unknown-linux-gnu-install_only_stripped.tar.gz"
APPIMAGETOOL_URL="https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage"
PYSIDE_VERSION="6.12.1"
VERSION="$(sed -n 's/^__version__ = "\(.*\)"/\1/p' desktop/forest_pc/__init__.py)"
ARCH="x86_64"
OUT="$ROOT/dist/Forest-${VERSION}-${ARCH}.AppImage"

mkdir -p "$WORK" "$ROOT/dist"

if [ ! -x "$PY_RUNTIME/bin/python3" ]; then
  echo "Downloading Python runtime..."
  curl -fsSL "$PBS_URL" -o "$WORK/python.tar.gz"
  rm -rf "$PY_RUNTIME"
  mkdir -p "$PY_RUNTIME"
  tar -xzf "$WORK/python.tar.gz" -C "$PY_RUNTIME" --strip-components=1
  rm -f "$WORK/python.tar.gz"
fi
if ! "$PY_RUNTIME/bin/python3" -c "import PySide6" >/dev/null 2>&1; then
  "$PY_RUNTIME/bin/python3" -m pip install --no-cache-dir "PySide6-Essentials==$PYSIDE_VERSION"
fi
if [ ! -x "$TOOL" ]; then
  echo "Downloading appimagetool..."
  curl -fsSL "$APPIMAGETOOL_URL" -o "$TOOL"
  chmod +x "$TOOL"
fi

rm -rf "$APPDIR"
mkdir -p "$APPDIR/usr/lib/forest-pc" "$APPDIR/usr/share/applications" "$APPDIR/usr/share/icons/hicolor/256x256/apps"
cp -a "$PY_RUNTIME/." "$APPDIR/usr/"
cp -a desktop/forest_pc "$APPDIR/usr/lib/forest-pc/"
find "$APPDIR/usr/lib/forest-pc" -name "__pycache__" -type d -prune -exec rm -rf {} +

PY="$APPDIR/usr"
SITE="$PY/lib/python3.12/site-packages"
PS="$SITE/PySide6"

# Remove docs, dev files and unused Python modules.
rm -rf "$PY/include" "$PY/share" "$SITE/pip" "$SITE/pip-"*.dist-info "$SITE/README.txt"
rm -rf "$SITE/PySide6_Essentials.json"
for d in test idlelib tkinter turtledemo ensurepip lib2to3 pydoc_data; do
  rm -rf "$PY/lib/python3.12/$d"
done
rm -f "$PY/lib/python3.12/lib-dynload"/_tkinter*.so
rm -rf "$PY/lib"/libtcl* "$PY/lib"/libtk* "$PY/lib"/tcl* "$PY/lib"/tk* "$PY/lib"/itcl*
find "$PY/bin" -mindepth 1 -maxdepth 1 ! -name 'python3*' -exec rm -rf {} +
find "$PY/lib/python3.12" -name "__pycache__" -type d -prune -exec rm -rf {} +

# Keep only the Qt modules and plugins that the widgets UI uses.
rm -rf "$PS/Qt/qml" "$PS/Qt/translations" "$PS/Qt/libexec" "$PS/Qt/metatypes" "$PS/Qt/resources"
rm -rf "$PS/assistant" "$PS/designer" "$PS/linguist" "$PS/lrelease" "$PS/lupdate" "$PS/qmlformat" \
  "$PS/qmllint" "$PS/qmlls" "$PS/doc" "$PS/glue" "$PS/include" "$PS/lib" "$PS/scripts" \
  "$PS/typesystems" "$PS/__pycache__"
find "$PS" -maxdepth 1 -name "*.pyi" -delete
find "$PS" -maxdepth 1 -type f -name "*.abi3.so" \
  ! -name "QtCore.abi3.so" ! -name "QtGui.abi3.so" ! -name "QtWidgets.abi3.so" ! -name "QtDBus.abi3.so" -delete
find "$PS/Qt/plugins" -mindepth 1 -maxdepth 1 -type d ! -name platforms ! -name xcbglintegrations -exec rm -rf {} +
find "$PS/Qt/plugins/platforms" -type f ! -name "libqxcb.so" ! -name "libqoffscreen.so" -delete
find "$PS/Qt/lib" -type f \
  ! -name "libQt6Core.so.6" ! -name "libQt6Gui.so.6" ! -name "libQt6Widgets.so.6" \
  ! -name "libQt6DBus.so.6" ! -name "libQt6XcbQpa.so.6" ! -name "libicu*.so.73" -delete
rm -rf "$SITE/shiboken6/include" "$SITE/shiboken6/__pycache__" "$SITE/shiboken6/lib"
find "$SITE/shiboken6" -name "*.pyi" -delete
rm -rf "$SITE/pyside6_essentials-"*.dist-info "$SITE/shiboken6-"*.dist-info

# Copy shared libraries that the bundled binaries need, except core system libs
# and GL drivers that must come from the host.
BLACKLIST='^(linux-vdso|ld-linux.*|libc|libm|libdl|libpthread|librt|libresolv|libutil|libnsl|libgcc_s|libGL|libEGL|libGLX|libGLdispatch|libdrm)\.so'
{
  printf '%s\0' "$APPDIR/usr/bin/python3.12" "$APPDIR/usr/lib/libpython3.12.so.1.0"
  find "$PS/Qt/lib" "$PS/Qt/plugins" "$SITE/shiboken6" -maxdepth 2 -type f -name "*.so*" -print0
  find "$PS" -maxdepth 1 -type f -name "*.so*" -print0
} | while IFS= read -r -d '' bin; do
  ldd "$bin" 2>/dev/null | awk '/=> \//{print $1, $3}' || true
done | sort -u | while read -r name path; do
  case "$name" in
    */*|ld-linux*) continue ;;
    libQt6*|libicu*|libpyside6*|libshiboken6*|libpython3*) continue ;;
  esac
  if ! echo "$name" | grep -Eq "$BLACKLIST"; then
    if [ ! -e "$APPDIR/usr/lib/$name" ]; then
      cp -L "$path" "$APPDIR/usr/lib/$name"
    fi
  fi
done

mkdir -p "$APPDIR/usr/share/applications" "$APPDIR/usr/share/icons/hicolor/256x256/apps"
cp desktop/forest-pc.desktop "$APPDIR/forest-pc.desktop"
cp desktop/forest-pc.png "$APPDIR/forest-pc.png"
cp desktop/forest-pc.desktop "$APPDIR/usr/share/applications/forest-pc.desktop"
cp desktop/forest-pc.png "$APPDIR/usr/share/icons/hicolor/256x256/apps/forest-pc.png"

cat > "$APPDIR/AppRun" <<'EOF'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
export PYTHONHOME="$HERE/usr"
export PYTHONNOUSERSITE=1
export PYTHONDONTWRITEBYTECODE=1
export PYTHONPATH="$HERE/usr/lib/forest-pc"
export LD_LIBRARY_PATH="$HERE/usr/lib:$HERE/usr/lib/python3.12/site-packages/PySide6/Qt/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
exec "$HERE/usr/bin/python3" -s -m forest_pc "$@"
EOF
chmod +x "$APPDIR/AppRun"
ln -sf ../../AppRun "$APPDIR/usr/bin/forest-pc"

echo "Building $OUT..."
ARCH="$ARCH" "$TOOL" --appimage-extract-and-run --no-appstream "$APPDIR" "$OUT"
echo "Built $OUT ($(du -h "$OUT" | cut -f1))"
