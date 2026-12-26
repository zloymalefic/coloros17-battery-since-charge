# Since charge tab for ColorOS 17 Battery

[Русская версия](README.ru.md)

A Zygisk module that adds a third tab, "Since charge", to the stock Battery screen in ColorOS 17.
It shows the battery used, the battery level, screen-on and screen-off time and the app list since the last charge to 100%.

**Only for ColorOS 17.** The module relies on the internals of its Battery app, so it is not expected to work on other systems or ColorOS versions.

**Status: 0.4.0, an early version.** The tab, graphs and app list work on a phone. The "Detailed stats" page is new.

Written for a OnePlus 13 with Battery 1.3.7, Android 17, arm64, KernelSU and Zygisk Next.

See the [user guide](docs/guide.md) for how to read the tab and what to do when something goes wrong.

## Install

1. Download the ZIP from the [latest release](https://github.com/zloymalefic/coloros17-battery-since-charge/releases/latest), install it in KernelSU > Modules and reboot.
2. Open Settings > Battery and pick the third tab.

From 0.3.0 on, KernelSU offers new versions itself: press Update on the module, then reboot.

## Turn off

Switch the module off or remove it in KernelSU, then reboot. It changes no system files.

If the tab hits an error, the stock screen comes back by itself. After three crashes in a row, each soon after the screen opens, the module stops loading its tab until it is updated.

## Log

Press the module's action button in KernelSU. The log is saved to `Download/since_charge_log.txt`, and the share menu opens with its last lines. Nothing is sent until you pick where. It holds versions, block numbers, times and errors, but no app names.

## How it works

- The code loads only into `com.oplus.battery:ui`. No methods are hooked.
- The tab is a third segment in the app's own switch, and the row of times uses the app's own layout.
- Screen time comes from the app's own interval query, which is found by its shape rather than by its obfuscated name.
- The system stores statistics in half-hour blocks, so the start of the period can be off by up to about 15 minutes, or half an hour when it comes from the history.
- The drain rate and the forecast are estimates from the battery level at the end of each half hour. The rate with the screen off comes from half hours when it stayed off.
- Tapping an app does nothing in this tab: the stock details page only supports today and the last 7 days.
- When the stock header says 100%, its time is used. After a partial charge the last 100% is looked up in the history. If it is not there, the tab says so instead of showing zeros.

## Build

GitHub Actions builds the ZIP on every push. To release, set `VERSION`, add notes to `CHANGELOG.md` and push a matching tag such as `v0.3.0`. To build on Linux, set `ANDROID_HOME` and `ANDROID_NDK_HOME`, then run `bash build.sh`. A second job renders the tab content with made-up data on an emulator and uploads screenshots.
