#!/usr/bin/env bash
# The screenshots of the iPad screenshot job (.github/workflows/ios-ipad-sim.yml): every simulator
# it picks, upright and in landscape, the home page and an album page. Landscape pictures are
# turned upright when the app turned (turn_upright).
#
# Needs the simulator app built under src-tauri/gen/apple/build, and TEST_LOGIN and ALBUM_ROUTE
# from the server step. ONLY_DEVICE (a name from pick_devices) limits it to that device.
# Writes screenshots/ and logs/.
#
# A device that fails does not stop the others: the step fails at the end and names it.
# An app that is gone when a picture is due (it crashed) fails its device.
# Written for the runner's /bin/bash 3.2 (no mapfile, no empty arrays under set -u).
#
# Sourcing the file only defines the functions (.github/scripts/ipad-sim-shots.test.sh).
set -euo pipefail

# Set by main.
bundle=""
executable=""
app=""

# The app's line in the simulator's launchd list ("<pid> <status> UIKitApplication:<bundle>[…]"),
# or "not running".
app_state() {
  local udid=$1 list
  if ! list=$(xcrun simctl spawn "$udid" launchctl list < /dev/null 2>&1); then
    echo "launchctl list failed: $list"
    return 0
  fi
  grep -F "$bundle" <<< "$list" || echo "not running"
}

# One screenshot to <file>. A device with more than one screen (the iPhone Duo) has no default
# display; simctl then refuses and names the screens:
#   --display=3  LCD-1 (primary-1) 2007x2853
# Each named screen gets its own file, <file without .png>-display<id>-<size>.png.
# Succeeds when at least one picture was written.
capture() {
  local udid=$1 file=$2 out displays id size written=0
  if out=$(xcrun simctl io "$udid" screenshot "$file" < /dev/null 2>&1); then
    echo "$out"
    return 0
  fi
  displays=$(sed -nE 's/^[[:space:]]*--display=([^[:space:]]+)[[:space:]].*[[:space:]]([0-9]+x[0-9]+)[[:space:]]*$/\1 \2/p' <<< "$out")
  if [ -z "$displays" ]; then
    echo "$out" >&2
    return 1
  fi
  while read -r id size; do
    if xcrun simctl io "$udid" screenshot --display="$id" "${file%.png}-display$id-$size.png" < /dev/null; then
      written=$((written + 1))
    else
      echo "::warning::$file: no screenshot of display $id ($size)"
    fi
  done <<< "$displays"
  [ "$written" -gt 0 ]
}

# shoot <udid> <name> <orientation> <page> <route> <seconds to wait>
shoot() {
  local udid=$1 name=$2 orientation=$3 page=$4 route=$5 wait=$6
  local base="$name-$orientation-$page" launched state
  xcrun simctl terminate "$udid" "$bundle" < /dev/null > /dev/null 2>&1 || true
  echo "$base: after terminate: $(app_state "$udid")"
  launched=$(SIMCTL_CHILD_PSYSONIC_TEST_ORIENTATION="$orientation" \
    SIMCTL_CHILD_PSYSONIC_TEST_LOGIN="$TEST_LOGIN" \
    SIMCTL_CHILD_PSYSONIC_TEST_ROUTE="$route" \
    xcrun simctl launch --stdout="$PWD/logs/$base.out.log" --stderr="$PWD/logs/$base.err.log" \
      "$udid" "$bundle" < /dev/null)
  echo "$base: launched: $launched"
  # First launch of a device: login and the first library sync take longer.
  sleep "$wait"
  state=$(app_state "$udid")
  echo "$base: before the screenshot: $state"
  # A picture of the home screen is no picture of the app: the device fails, and the
  # simulator's log and the crash report (collect_crashes) say why.
  if [ "$state" = "not running" ]; then
    echo "::error::$base: the app is not running when the screenshot is taken"
    xcrun simctl spawn "$udid" log show --last 2m --style compact \
      --predicate "process == \"$executable\" OR (process == \"runningboardd\" AND eventMessage CONTAINS \"$bundle\")" \
      < /dev/null > "logs/$base.system.log" 2>&1 || true
    return 1
  fi
  capture "$udid" "screenshots/$base.png"
  if [ "$orientation" = landscape ]; then turn_upright "$udid" "$base"; fi
}

# The app's own log file (psysonic-cli.log in its data container), or nothing.
app_log_path() {
  local udid=$1 data
  data=$(xcrun simctl get_app_container "$udid" "$bundle" data < /dev/null 2> /dev/null) || return 0
  find "$data" -type f -name psysonic-cli.log 2> /dev/null | head -n 1 || true
}

# turn_upright <udid> <picture name>: simctl takes every picture as the screen is built,
# upright. When the app log says the scene turned to landscape (orientation 3, the one side
# sim_screenshots.rs asks for), the interface lies on its side in the picture: it is turned
# back 90° anticlockwise. A turn UIKit refused leaves the picture as it is.
turn_upright() {
  local udid=$1 base=$2 log turned file
  log=$(app_log_path "$udid")
  if [ -z "$log" ]; then return 0; fi
  turned=$(grep -h 'after the request: scene orientation' "$log" | tail -n 1 \
    | sed -nE 's/.*scene orientation ([0-9]+).*/\1/p' || true)
  echo "$base: scene orientation in the app log: ${turned:-none}"
  if [ "$turned" != 3 ]; then return 0; fi
  for file in "screenshots/$base.png" "screenshots/$base"-display*.png; do
    if [ -f "$file" ]; then sips -r 270 "$file" > /dev/null; fi
  done
}

# run_device <name> <udid>
run_device() {
  local name=$1 udid=$2 first=60 orientation
  xcrun simctl bootstatus "$udid" -b < /dev/null > /dev/null
  xcrun simctl ui "$udid" appearance dark < /dev/null
  xcrun simctl status_bar "$udid" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 < /dev/null
  xcrun simctl io "$udid" enumerate < /dev/null > "logs/$name-screens.txt" 2>&1 || true
  xcrun simctl install "$udid" "$app" < /dev/null
  for orientation in portrait landscape; do
    # The iPhone turns only in the full-screen player; one upright set is enough.
    if [ "$name" = iphone ] && [ "$orientation" = landscape ]; then continue; fi
    shoot "$udid" "$name" "$orientation" home "" "$first"
    first=20
    shoot "$udid" "$name" "$orientation" album "$ALBUM_ROUTE" 20
  done
}

# shoot_devices <device list>: lines of "<name> <udid> <model>". Writes the names of the devices
# that failed to failed.txt. Call it as a plain command, never inside `if`, `&&` or `||`: bash
# ignores set -e there, also in the subshells below, and a failed step would go unnoticed.
shoot_devices() {
  local list=$1 name udid model status
  : > failed.txt
  # The list comes in on its own descriptor: simctl must not read it from stdin.
  while read -r -u 3 name udid model; do
    echo "::group::$name ($model)"
    # A subshell of its own, so set -e ends this device only.
    set +e
    (
      set -e
      run_device "$name" "$udid"
    )
    status=$?
    set -e
    collect_app_log "$udid" "$name"
    xcrun simctl shutdown "$udid" < /dev/null > /dev/null 2>&1 || true
    echo "::endgroup::"
    if [ "$status" -ne 0 ]; then
      echo "::error::$name ($model) stopped with exit code $status"
      echo "$name" >> failed.txt
    fi
  done 3< "$list"
}

# The newest of each kind on the runner: narrow, medium and wide windows, and the Duo.
pick_devices() {
  xcrun simctl list devices available -j | python3 -c '
import json, re, sys
runtimes = json.load(sys.stdin)["devices"]
def version(runtime):
    return [int(n) for n in re.findall(r"\d+", runtime.rsplit(".", 1)[-1])]
wanted = [("iphone", r"^iPhone \d+$"), ("iphone-duo", r"^iPhone Duo"),
          ("ipad-mini", r"^iPad mini"), ("ipad-pro-11", r"^iPad Pro 11"),
          ("ipad-pro-13", r"^iPad Pro 13")]
ios = sorted((r for r in runtimes if ".iOS-" in r), key=version, reverse=True)
for label, pattern in wanted:
    found = next((d for r in ios for d in runtimes[r] if re.search(pattern, d["name"])), None)
    if found:
        print(label, found["udid"], re.sub(r"[^A-Za-z0-9]+", "-", found["name"]).strip("-"))
    else:
        print(f"::warning::no simulator matching {pattern}", file=sys.stderr)
'
}

# The app's own log file to logs/<name>.app.log. The files of simctl launch --stdout/--stderr
# stay empty for this app.
collect_app_log() {
  local udid=$1 name=$2 log
  log=$(app_log_path "$udid")
  if [ -n "$log" ]; then
    cp "$log" "logs/$name.app.log" || echo "::warning::$name: the app log was not copied"
  else
    echo "::warning::$name: no psysonic-cli.log in the app's data container"
  fi
}

# only_device <name>: the line of device <name> from the device list on stdin; every line for
# "all" or "". Fails when the runner has no simulator of that kind.
only_device() {
  local wanted=$1 name rest found=0
  while read -r name rest; do
    if [ -z "$wanted" ] || [ "$wanted" = all ] || [ "$wanted" = "$name" ]; then
      echo "$name $rest"
      found=1
    fi
  done
  if [ -n "$wanted" ] && [ "$wanted" != all ] && [ "$found" = 0 ]; then
    echo "::error::no simulator for $wanted on this runner" >&2
    return 1
  fi
}

# Crash reports of the app written since <marker>, into logs/crash.
collect_crashes() {
  local marker=$1 report
  { find "$HOME/Library/Logs/DiagnosticReports" -type f -newer "$marker" -name "*$executable*" 2> /dev/null || true; } \
    | while read -r report; do
      mkdir -p logs/crash
      cp "$report" logs/crash/
    done
}

main() {
  local marker
  app=$(find src-tauri/gen/apple/build -type d -name '*.app' -not -path '*.xcarchive/*' -not -path '*/PlugIns/*' | head -n 1)
  if [ -z "$app" ]; then echo "::error::No simulator app in src-tauri/gen/apple/build"; exit 1; fi
  bundle=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Info.plist")
  executable=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$app/Info.plist")
  echo "app: $app ($bundle, $executable)"
  echo "UIRequiresFullScreen: $(/usr/libexec/PlistBuddy -c 'Print :UIRequiresFullScreen' "$app/Info.plist" 2>&1 || true)"
  mkdir -p screenshots logs
  marker=$(mktemp)

  pick_devices > all-devices.txt
  only_device "${ONLY_DEVICE:-all}" < all-devices.txt > devices.txt
  cat devices.txt
  shoot_devices devices.txt
  collect_crashes "$marker"

  {
    echo "### Screenshots"
    ls screenshots | sed 's/^/- /'
    if [ -s failed.txt ]; then
      echo "### Devices that failed"
      sed 's/^/- /' failed.txt
    fi
  } | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
  [ ! -s failed.txt ]
}

if [ "${BASH_SOURCE[0]}" = "$0" ]; then
  main "$@"
fi
