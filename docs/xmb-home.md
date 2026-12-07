# XMB home screen

An optional home screen for this fork: a cross-media bar instead of the tile grid. Categories run across
(Settings, Music, Video, TV, Network) and the TV's own apps and HDMI inputs run down under them, over an
animated wave background. It is off by default.

## Turn it on

1. In `launcher/app/src/main/res/values/config.xml`, set `<bool name="xmb_home">true</bool>`.
2. Build and install as usual, from the repo root:
   `powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost <tv ip>`
   (macOS/Linux: `TV_HOST=<tv ip> launcher/build-and-install.sh`).

A pushed theme can also turn it on or off without a rebuild, with `"xmb_home": true` in its `config.json`.

## Using it

| Remote or controller | Does |
|---|---|
| Left / Right | Change category |
| Up / Down | Move through the list (hold to repeat) |
| OK, or A on a controller | Open the app or input, or choose |
| Back, or B on a controller | Close a menu |
| Home | Back to this screen |

Settings holds Theme (Classic blue, the monthly colour or any month), Date and time format, Night dimming,
TV settings and About. Apps are sorted by what they declare: music apps under Music, browsers under Network,
everything else under Video. The TV category lists Live TV (`live_tv_package`) and the HDMI inputs the TV reports.

## How it works

`XmbHome` puts a WebView over `assets/xmb/index.html` and gives the page a small bridge, `window.XmbHost`, that
lists apps and inputs and opens them. `MainActivity` keeps Home, its intent filters and the Home guard, and
hands its lifecycle and keys to `XmbHome` when the switch is on. The page is local: it loads nothing from the
network, the WebView refuses any navigation and the manifest still has no `INTERNET` permission.

The page draws the wave with WebGL. On a TV with a slow GPU it may stutter; if it does, say so and a lighter
background can be added.

## Licence

The page's layout, timings, monthly background and procedural wave are ported from
[OpenXMB](https://github.com/phenom64/OpenXMB) (© 2025-2026 Syndromatic Ltd and contributors, GPL-3.0-or-later),
so `assets/xmb/index.html` is GPL-3.0-or-later, not MIT. Its icons are original.

## Not for upstream

Upstream keeps WebView out of the launcher, and `tests/test_launcher_no_network.py` fails on `XmbHome.java`
for that reason. This feature stays in this fork.
