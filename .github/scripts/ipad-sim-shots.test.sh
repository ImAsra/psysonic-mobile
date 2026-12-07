#!/usr/bin/env bash
# Tests for ipad-sim-shots.sh with a stand-in for xcrun: no simulator needed.
# The screenshot job runs it first, with the runner's /bin/bash 3.2.
set -euo pipefail

here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
# shellcheck source=ipad-sim-shots.sh
. "$here/ipad-sim-shots.sh"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
mkdir -p screenshots logs
calls="$work/calls.txt"
: > "$calls"

bundle=dev.example.app
executable=Example
app=/apps/Example.app
TEST_LOGIN='{"url":"http://127.0.0.1:4533","username":"user","password":"placeholder"}'
ALBUM_ROUTE=/album/release-1
FAIL_DISPLAY=""

sleep() { :; }

# The stand-in. Devices: DUO has two screens and no default display; BROKENINSTALL fails to
# install; BROKENSHOT cannot take a screenshot; GONE has no app running. Only PHONE's app has
# written its log file, and its scene turned to landscape (3).
mkdir -p "$work/containers/PHONE/tmp"
printf '%s\n' "[12:00:00] app log line" \
  "[12:00:01] [sim-screenshots] after the request: scene orientation 3, controller allows 30" \
  > "$work/containers/PHONE/tmp/psysonic-cli.log"
sips() { echo "sips $*" >> "$calls"; }
xcrun() {
  echo "$*" >> "$calls"
  [ "$1" = simctl ] || return 99
  shift
  case "$1" in
    io)
      local udid=$2 op=$3 display="" file="" arg
      shift 3
      case "$op" in
        enumerate) echo "ports of $udid" ;;
        screenshot)
          for arg in "$@"; do
            case "$arg" in
              --display=*) display=${arg#--display=} ;;
              *) file=$arg ;;
            esac
          done
          # The message simctl 27.2 gave for the iPhone Duo, word for word.
          if [ "$udid" = DUO ] && [ -z "$display" ]; then
            printf '%s\n' 'Detected file type from extension: PNG' \
              'An error was encountered processing the command (domain=NSPOSIXErrorDomain, code=22):' \
              'Cannot choose between 2 displays. Specify one with --display:' \
              '    --display=3  LCD-1 (primary-1) 2007x2853' \
              '    --display=1  LCD (primary) 1398x2034' \
              'Invalid argument' >&2
            return 22
          fi
          if [ "$udid" = BROKENSHOT ]; then echo "screenshot failed" >&2; return 1; fi
          if [ -n "$FAIL_DISPLAY" ] && [ "$display" = "$FAIL_DISPLAY" ]; then return 1; fi
          : > "$file"
          echo "Wrote screenshot to: $file" >&2
          ;;
      esac
      ;;
    install) [ "$2" != BROKENINSTALL ] ;;
    get_app_container)
      [ "$2" != BROKENINSTALL ] || return 1
      echo "$work/containers/$2"
      ;;
    launch)
      echo "handed over: orientation=${SIMCTL_CHILD_PSYSONIC_TEST_ORIENTATION:-} route=${SIMCTL_CHILD_PSYSONIC_TEST_ROUTE:-} login=${SIMCTL_CHILD_PSYSONIC_TEST_LOGIN:-}" >> "$calls"
      echo "$bundle: 1234"
      ;;
    spawn)
      if [ "$3" = launchctl ]; then
        printf 'PID\tStatus\tLabel\n'
        if [ "$2" != GONE ]; then printf '1234\t0\tUIKitApplication:%s[ab12][rb-legacy]\n' "$bundle"; fi
      fi
      ;;
    *) ;;
  esac
}

failures=0
check() {
  local description=$1
  shift
  if "$@"; then
    echo "ok   $description"
  else
    echo "FAIL $description"
    failures=$((failures + 1))
  fi
}
not() { ! "$@"; }
exists() { [ -f "$1" ]; }
missing() { [ ! -f "$1" ]; }
lists() { grep -qx "$1" failed.txt; }
called() { grep -qF -- "$1" "$calls"; }
not_called() { ! grep -qF -- "$1" "$calls"; }
# in_order <call> <call> …: each call is made, the first of each after the first of the one before.
in_order() {
  local last=0 line
  for call in "$@"; do
    line=$(grep -n -F -- "$call" "$calls" | head -n 1 | cut -d: -f1)
    [ -n "$line" ] && [ "$line" -gt "$last" ] || return 1
    last=$line
  done
}

# capture: one screen.
check "one screen: one picture" capture PHONE screenshots/phone.png
check "one screen: the file" exists screenshots/phone.png

# capture: the Duo, every screen it names.
check "two screens: succeeds" capture DUO screenshots/duo.png
check "two screens: the inner screen" exists screenshots/duo-display3-2007x2853.png
check "two screens: the outer screen" exists screenshots/duo-display1-1398x2034.png
check "two screens: no picture without a display" missing screenshots/duo.png

# capture: one of two screens fails, the other still counts.
FAIL_DISPLAY=1
check "one of two screens fails: succeeds" capture DUO screenshots/duo-half.png
check "one of two screens fails: the other picture" exists screenshots/duo-half-display3-2007x2853.png
FAIL_DISPLAY=""

# capture: a failure that names no screens.
if capture BROKENSHOT screenshots/broken.png 2> /dev/null; then result=0; else result=1; fi
check "screenshot error: fails" [ "$result" = 1 ]

# app_state.
check "app running: its launchd line" [ "$(app_state PHONE)" = "$(printf '1234\t0\tUIKitApplication:%s[ab12][rb-legacy]' "$bundle")" ]
check "app gone: not running" [ "$(app_state GONE)" = "not running" ]

# only_device: one device of the list, every device, or a failure for one the runner lacks.
printf '%s\n' "iphone U1 iPhone-17" "ipad-pro-11 U2 iPad-Pro-11" > all-devices.txt
check "one device: its line only" [ "$(only_device ipad-pro-11 < all-devices.txt)" = "ipad-pro-11 U2 iPad-Pro-11" ]
check "all: every device" [ "$(only_device all < all-devices.txt | wc -l | tr -d ' ')" = 2 ]
check "nothing chosen (pull request): every device" [ "$(only_device "" < all-devices.txt | wc -l | tr -d ' ')" = 2 ]
if only_device ipad-pro-13 < all-devices.txt > /dev/null 2> only.log; then result=0; else result=1; fi
check "device the runner lacks: fails" [ "$result" = 1 ]
check "device the runner lacks: named" grep -q "::error::no simulator for ipad-pro-13" only.log

# shoot_devices: a failing device stops itself, not the ones after it.
printf '%s\n' \
  "ipad-a BROKENINSTALL iPad-A" \
  "ipad-b BROKENSHOT iPad-B" \
  "iphone-duo DUO iPhone-Duo" \
  "ipad-c PHONE iPad-C" > devices.txt
rm -f screenshots/*
: > "$calls"
shoot_devices devices.txt > shoot.log 2>&1
check "failed install: listed" lists ipad-a
check "failed install: nothing launched after it" not_called "simctl launch --stdout=$work/logs/ipad-a-"
check "failed screenshot: listed" lists ipad-b
check "failed screenshot: stops after the first picture" not_called "simctl launch --stdout=$work/logs/ipad-b-portrait-album"
check "Duo: not listed" not lists iphone-duo
check "Duo: inner screen, landscape album" exists screenshots/iphone-duo-landscape-album-display3-2007x2853.png
check "device after the failures: not listed" not lists ipad-c
check "device after the failures: all four pictures" [ "$(ls screenshots/ipad-c-* | wc -l | tr -d ' ')" = 4 ]
check "every device shut down" [ "$(grep -c '^simctl shutdown' "$calls")" = 4 ]
check "album page: orientation, route and login handed over" \
  called "handed over: orientation=landscape route=/album/release-1 login=$TEST_LOGIN"
check "home page: no route" called "handed over: orientation=portrait route= login=$TEST_LOGIN"
check "turned app: landscape picture turned upright once taken" in_order \
  "simctl io PHONE screenshot screenshots/ipad-c-landscape-home.png" "sips -r 270 screenshots/ipad-c-landscape-home.png"
check "turned app: landscape album turned upright" called "sips -r 270 screenshots/ipad-c-landscape-album.png"
check "turned app: upright pictures left as they are" not_called "sips -r 270 screenshots/ipad-c-portrait"
check "no app log: landscape pictures left as they are" not_called "sips -r 270 screenshots/iphone-duo"
check "app log: kept" grep -q "app log line" logs/ipad-c.app.log
check "app log: none without an installed app" missing logs/ipad-a.app.log
check "app log: a warning when there is none" grep -q "::warning::iphone-duo: no psysonic-cli.log" shoot.log

# turn_upright: a turn UIKit refused (1) leaves the picture; a turned Duo has each screen's
# picture turned.
mkdir -p "$work/containers/REFUSED/tmp" "$work/containers/TURNEDDUO/tmp"
echo "[t] [sim-screenshots] after the request: scene orientation 1, controller allows 2" \
  > "$work/containers/REFUSED/tmp/psysonic-cli.log"
echo "[t] [sim-screenshots] after the request: scene orientation 3, controller allows 30" \
  > "$work/containers/TURNEDDUO/tmp/psysonic-cli.log"
: > screenshots/refused-landscape-home.png
: > screenshots/duo-t-landscape-home-display1-1398x2034.png
: > screenshots/duo-t-landscape-home-display3-2007x2853.png
: > "$calls"
turn_upright REFUSED refused-landscape-home > /dev/null
turn_upright TURNEDDUO duo-t-landscape-home > /dev/null
check "turn refused: picture left as it is" not_called "sips -r 270 screenshots/refused"
check "Duo turned: outer screen upright" called "sips -r 270 screenshots/duo-t-landscape-home-display1-1398x2034.png"
check "Duo turned: inner screen upright" called "sips -r 270 screenshots/duo-t-landscape-home-display3-2007x2853.png"

# The iPhone takes no landscape set.
printf '%s\n' "iphone PHONE iPhone-17" > devices.txt
rm -f screenshots/*
shoot_devices devices.txt > shoot.log 2>&1
check "iPhone: upright only" [ "$(ls screenshots | tr '\n' ' ')" = "iphone-portrait-album.png iphone-portrait-home.png " ]

# An app that is gone at screenshot time (it crashed) fails its device: no picture of the
# home screen, its system log kept, and the devices after it still run.
printf '%s\n' "ipad-d GONE iPad-D" "ipad-e PHONE iPad-E" > devices.txt
rm -f screenshots/* logs/*
shoot_devices devices.txt > shoot.log 2>&1
check "app gone: reported" grep -q "::error::ipad-d-portrait-home: the app is not running" shoot.log
check "app gone: system log kept" exists logs/ipad-d-portrait-home.system.log
check "app gone: no picture" not exists screenshots/ipad-d-portrait-home.png
check "app gone: stops after the first picture" not_called "simctl launch --stdout=$work/logs/ipad-d-portrait-album"
check "app gone: listed" lists ipad-d
check "device after it: not listed" not lists ipad-e
check "device after it: all four pictures" [ "$(ls screenshots/ipad-e-* | wc -l | tr -d ' ')" = 4 ]

if [ "$failures" -gt 0 ]; then
  echo "$failures failed"
  exit 1
fi
echo "all passed"
