# User guide

[Русская версия](guide.ru.md)

This module is only for ColorOS 17. It adds a "Since charge" tab to the stock Battery screen, next to "Today" and "Last 7 days".

## Requirements

- ColorOS 17 on Android 17, arm64
- Battery app 1.3.7. On other versions the tab may not appear.
- KernelSU with Zygisk Next

It has been tried on one phone so far, a OnePlus 13.

## Install

1. Download the ZIP from the [latest release](https://github.com/zloymalefic/coloros17-battery-since-charge/releases/latest).
2. In KernelSU, open Modules and install the ZIP.
3. Reboot, then open Settings > Battery and pick the third tab.

## Update

1. In KernelSU, open Modules. When a new version is out, the module shows an Update button. The phone needs internet access and the module must be on.
2. Press Update, confirm and reboot.

This works from version 0.3.0 on. From an older version, install the new ZIP over it once.

## What the tab shows

| Part | Meaning |
| --- | --- |
| Header | Time since the last charge to 100% |
| Battery usage | Battery used in the period, as counted by the Battery app |
| First graph | Battery level. Green bars are hours when the battery was charged. Dashed bars are the forecast for the next 12 hours. |
| Screen times | Active time with the screen on and off |
| Second graph | The same activity over time: dark blue with the screen on, light blue with it off |
| Detailed stats | Opens the page described below |
| App list | Share of the usage and time for each app. The bar shows time on screen in blue and in the background in orange. The first five are shown, and the button below opens the rest. |

A partial charge does not restart the period. Only a charge to 100% does.

One bar covers an hour. For periods longer than about a day and a half, each bar covers several hours.

## Detailed stats

| Part | Meaning |
| --- | --- |
| Forecast | Screen time left if you use the phone without a break, and when the battery runs out at your average pace |
| Drain rate | Where the used battery went: by day with the screen on, by day with it off, and from 0:00 to 7:00. The percent per hour is under each number. |
| Recent charges | Up to five charges from the last two weeks, with the level before and after |

The forecast appears after about two hours and 5% of use. The drain rate also needs about two hours with the screen off. Both are estimates: the system stores the battery level once every half hour, in whole percents.

## Limits

- The system keeps statistics in half-hour blocks, so the start of the period can be off by up to half an hour.
- If the last charge to 100% is no longer in the history, the tab says there is no data.
- Tapping an app does nothing in this tab. The stock details page only supports today and the last 7 days.

## Troubleshooting

**The tab is missing.** Check that Zygisk Next is on and that the module is enabled in KernelSU, then reboot. Check the Battery app version too.

**The tab disappeared.** After an error the stock screen comes back by itself. After three crashes in a row the module stops adding the tab until it is updated.

**Reporting a problem.** Press the module's action button in KernelSU. It saves `Download/since_charge_log.txt` and opens the share menu with its last lines. The file holds versions, block numbers, times and errors, but no app names. Attach it to a [new issue](https://github.com/zloymalefic/coloros17-battery-since-charge/issues/new). Issues are public, so read the file first.

## Turn off or remove

Switch the module off or remove it in KernelSU, then reboot. It changes no system files.
