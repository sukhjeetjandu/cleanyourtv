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

| Hold OK, or Menu | On an app: Move, Rename, Change icon (a glass glyph), Hide from home |
| While moving | Up / Down reorder, Left / Right carry the app to the next category, OK (or Back) puts it down |

Settings holds Theme (Classic blue, the Frutiger Aero aquarium, the monthly colour or any month), Date and time format, Night dimming,
Sounds (Aero: soft glass taps and droplets, all in E major pentatonic; Classic: the first clicks and chime; or Off; made in the page,
no sound files), Startup intro
(a short light-and-chord intro the first time Home opens after the TV restarts, from Android's boot count; any key skips it),
Background animation (switch the wave off on a slow TV), App icons (XMB glass: each known app has its own white glass glyph, drawn
for this page; other apps get a grey-white copy of their icon that turns colour when selected; the original colours; or Aero gloss,
the glass glyphs with an aqua tint, a stronger shine and a small reflection), Seasonal touches, Decoration style (8-bit or Smooth),
Aquarium life (Lively, Calm, or Still water with no fish), Hidden apps (show a hidden app again), App order (back to the organised
order), TV settings and About.

The **Frutiger Aero aquarium** theme swaps the wave for a rendered reef in the style of a 2000s aquarium screensaver: coral rocks
on either side, open turquoise water in the middle for the menu, sun rays and a shimmer moving over it, rising bubbles, and
clownfish, a blue tang, yellow tangs, anthias and a Moorish idol swimming in small schools (their tails bend as they swim; fish
farther back are smaller and take on the water's colour). Aquarium life sets how many. Night dimming darkens it too, and
Background animation off leaves one still frame.

Its pictures are in `assets/xmb/aq-art.js`, as data URLs, because WebGL refuses an image loaded from a `file://` page. They were
generated for this page on a Mac with FLUX.1 [schnell] (Apache-2.0, through `mflux`, 4-bit, 4 steps) and are original to it:

| Picture | Size | Seed | Prompt (abridged) |
|---|---|---|---|
| Backdrop | 1344 × 768 | 42 | Underwater 3D render into a tropical reef, no tank walls or surface; a small coral outcrop on the far left, a taller one on the right quarter; open clear water between, turquoise to aqua green; pale sand; sun rays from the top left; early 2000s screensaver aesthetic; no fish |
| Clownfish, anthias, blue tang | 1024 × 640 | 2 | A single *(species)*, photorealistic 3D render, exact side profile facing right, glossy, light from the top left, on a flat pure green (#00ff00) background |
| Yellow tang | 1024 × 640 | 1 | the same |
| Moorish idol | 1024 × 640 | 8 | the same, with its banding and trailing dorsal filament described |

The fish were cut out from the green by how far green leads the other channels, with the green spill pulled off their edges,
then cropped, sized (115–200 px long) and saved as WebP.

With the "Original (changes each month)" theme, a single month, or the aquarium (which follows the calendar month), Seasonal
touches adds a layer over the background. In the 8-bit style (the default) every decoration is a hand-made sprite on a 320 × 180
pixel canvas in a fixed 16-colour palette, moving in steps at 12 frames a second; the Smooth style is the original layer, drawn at
the screen's full resolution: January snow, February hearts, March green leaves, April rain, May blossom petals, June sun glow, July
fireflies, August warm haze, September falling maple and autumn leaves, October Halloween (full moon, bats, floating jack-o'-lanterns, embers
and a low purple mist), November birthday confetti
and balloons, December snow and coloured lights. Classic blue has none. Apps start in an organised order kept in the page (`DEFAULT_ARR`, with each app's glyph in `APP_GLYPH`); Move changes
it and the page remembers the new order. Apps it doesn't list go by kind: music apps under Music, browsers under Network, video and streaming apps under Video (Android's video
category or a known name such as kodi, stremio or tube), and everything else under Apps. The TV category lists
Live TV (`live_tv_package`) and the HDMI inputs the TV reports. OK opens an item when it is released, so that
holding it can open the item's options instead.

## How it works

`XmbHome` puts a WebView over `assets/xmb/index.html` and gives the page a small bridge, `window.XmbHost`, that
lists apps and inputs and opens them. `MainActivity` keeps Home, its intent filters and the Home guard, and
hands its lifecycle and keys to `XmbHome` when the switch is on. The page is local: it loads nothing from the
network, the WebView refuses any navigation and the manifest still has no `INTERNET` permission.

The page draws the wave with WebGL at the screen's full resolution and 30 frames a second. The background gradient is
drawn once into a texture and copied each frame (it changes every 30 seconds at most), and the menu is redrawn only
while it moves. On a TCL G08 (Mali-G52) the median frame went from 150 ms to 19 ms. If it still feels slow,
turn Settings > Background animation off. The aquarium draws its water and fish at half resolution and lets the screen scale
them up: at full resolution its median frame on a TCL Smart TV Pro (Android 14) was 121 ms, at half it is 15 ms.

Two review pages open from the same file in a browser: `index.html#sprites` (every 8-bit sprite and frame at 8×) and `index.html#sounds` (each sound on a button or keys 1–8, Aero or
Classic).

The 8-bit decorations and Aero sounds were built from [a written plan](plans/frutiger-aquarium.md), which holds their palette and
sound rules. Its aquarium section (drawn toy-like objects) was replaced by the rendered reef above, after a look at it on the TV.

## Licence

The page's layout, timings, monthly background and procedural wave are ported from
[OpenXMB](https://github.com/phenom64/OpenXMB) (© 2025-2026 Syndromatic Ltd and contributors, GPL-3.0-or-later),
so `assets/xmb/index.html` is GPL-3.0-or-later, not MIT. Its icons are original.

## Not for upstream

Upstream keeps WebView out of the launcher, and `tests/test_launcher_no_network.py` fails on `XmbHome.java`
for that reason. This feature stays in this fork.
