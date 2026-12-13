#!/bin/bash
set -eu
cd "$(dirname "$0")"
adb_bin="${ADB:-$HOME/.local/bin/adb}"
device="${1:?请指定已授权的设备序列号或 IP:端口}"
"$adb_bin" -s "$device" install -r UKView.apk
"$adb_bin" -s "$device" shell am start -W -n tv.local.ukview/.Home
