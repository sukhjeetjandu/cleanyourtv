# Plan: Frutiger Aero aquarium background, with 8-bit decorations

For Claude Code, working in this repo on the `xmb-home` branch. Read the whole plan before you start.
SJ (the owner) wrote what he wants; this plan turns it into steps. Where the plan and SJ disagree, ask SJ.

## What SJ asked for

1. A new **theme** for the XMB home screen, picked in Settings → Theme next to the others: an **aquarium**, in the **Frutiger Aero** look of the mid-2000s
   (glossy, bright, clean water, sunbeams, fresh greens, optimism). The aquarium itself, meaning water, fish,
   bubbles, plants and sand, is all Aero.
2. **The seasonal decorations in 8-bit pixel art**: snow, Christmas lights, hearts, petals, leaves, confetti
   and the rest of the existing "Seasonal touches". Only those are pixel art.
3. **Original Aero sounds** for the menu, made in the page (see "Sounds").
4. **Stylised, not slop.** The result must look designed by one hand: deliberate shapes, one light direction,
   a fixed palette for each finish and a deliberate composition. Nothing generic, blurry, noisy or "AI-looking".

## Where things are

- The page: `launcher/app/src/main/assets/xmb/index.html` (one file, about 680 lines). Everything below goes in it.
- The bridge: `launcher/app/src/main/java/com/gathin/tvhome/XmbHome.java`. This plan needs **no Java change**.
- The user guide: `docs/xmb-home.md`. Update it at the end.
- In the page, know these before you start:
  - `S` (around line 145): settings read from `localStorage` through `store`. **Convention: index 0 is the
    default and usually means "On".** Keep it.
  - `CHOICES` (around line 204) and the Settings items (around line 192): how a setting gets a menu row and a
    picker. Copy the pattern exactly, including `sk` when the stored key differs.
  - `drawBG(now)` (around line 526) and the WebGL programmes: the wave and monthly background.
  - The seasonal layer (from around line 551): canvas `#fx`, `SEASON`, `COUNT`, `mk()`, `fxInit()`, `drawFX()`.
  - `frame(now)` (around line 656): UI only redraws while `now < uiUntil` or a picker is open, and the
    background redraws every `BG_MS` (33 ms) while `S.anim` is 0 (on), or once when `bgDirty` is set.

**Before any edit:** `git status` shows SJ's own uncommitted changes. Ask SJ whether to commit them first.
Never stash, reset or discard them.

## The art direction, which is the contract

### Two finishes, never mixed in one object

- **The aquarium is Aero:** smooth, glossy and bright, at full resolution. It covers the water gradient,
  sunbeams, surface shimmer and caustic light (WebGL), and the fish, bubbles, plants, rocks and sand (a 2D
  canvas at full resolution, see "Aero objects"). It has no pixel grid.
- **The seasonal decorations are 8-bit:** drawn on a low-resolution pixel canvas and scaled up with
  nearest-neighbour. That covers snow, Christmas lights, hearts, petals, leaves, confetti and every other
  seasonal item.

That contrast is the style: a glossy 2000s aquarium with crisp pixel seasonal touches floating in it. A pixel
sprite never gets a gradient, blur, glow, shadow or anti-aliasing, and no Aero object is ever pixelated.

### Aero objects (fish, bubbles, plants, sand)

- Draw them on a new full-resolution 2D canvas, `#aq`, above `#bg` and below `#px`. Size it like `#fx`
  (`fxFit()`), with `pointer-events:none`.
- **Pre-render every object once** at load into offscreen canvases (each fish frame, each bubble size, each
  plant) with Canvas 2D paths and gradients. Then each frame only does `drawImage` with translation, plus
  a small rotation for fish turning and plant sway. No path building per frame.
- **One light source, top left,** for everything. Each object has a base colour, a soft gradient from lighter
  at the top to deeper at the bottom, a crisp white specular highlight (a curved shape, not a dot), a thin
  lighter rim on the lit edge, and a darker rim on the shaded edge.
- **Bubbles** are the Aero signature: clear bodies (mostly transparent) with a bright curved highlight at the
  top left, a small secondary glint at the bottom right, a thin cyan-white rim, and a faint rainbow tint
  (cyan to pink) on the rim only.
- **Fish:** 3–4 original, simple, rounded shapes, toy-like and friendly, each in 2–3 colours from the Aero
  palette below with a glossy highlight along the back. Tails flex with a smooth sine on 2 pre-rendered frames
  blended by crossfade, or a small skew, never jittery.
- **Plants:** lush rounded leaves in Aero greens, glossy, swaying smoothly by rotating each plant from its
  base. **Sand:** a warm, clean gradient strip with a soft-curved edge and a few glossy pebbles and shells.
- **Aero palette** (objects use only these, plus white and transparency):
  sky `#5fd0ff`, aqua `#1fb5e9`, deep aqua `#0f7fc4`, foam `#dff8ff`, lime `#a6e85b`, leaf `#3fb54a`,
  leaf dark `#1d7a3c`, sand `#f6dc96`, sand shade `#d9b066`, coral `#ff7a59`, sun `#ffd23f`,
  pink `#ff8fd0`, violet `#7b5cff`.
- Motion is smooth, at the full frame rate the background already uses (`BG_MS`).

### The pixel canvas (seasonal decorations only)

- A new canvas, `#px`, sits above `#aq` and below the UI. Give it `pointer-events:none` and
  `image-rendering:pixelated`. It replaces the smooth `#fx` drawing whenever the decoration style is 8-bit.
- Internal resolution **320 × 180**, so one art pixel is 6 screen pixels at 1080p. CSS stretches it to fill the screen.
  `ctx.imageSmoothingEnabled = false`.
- **Every sprite is drawn at integer coordinates**: `Math.round` x and y before `drawImage`. Sub-pixel drawing
  is the most common source of mush. Movement is stored as floats and snapped only when drawn.
- Sprites are never scaled, rotated or drawn with partial alpha. Depth comes from palette (far = darker,
  bluer colours) and from which sprite is used, not from opacity or size.
- Animation is **stepped**: sprite frames change at 6–8 fps (light blinks, petal tumbles), and positions
  update at 12 fps (redraw `#px` only on a 12 fps tick, not every rAF). That gives the deliberate, toy-like
  motion of real 8-bit games, against the smooth Aero motion behind.

### The pixel palette: 16 colours, no others

Pixel sprites use only these colours. Name them in code by the letters shown, which are also what sprite
strings use.

| Letter | Hex | Use |
|---|---|---|
| `.` | transparent | |
| `n` | `#0b1d3a` | darkest outline, far silhouettes |
| `o` | `#134a8e` | deep water shade, far plants |
| `a` | `#1f8fd6` | aqua |
| `s` | `#5fd0ff` | sky |
| `f` | `#c9f4ff` | foam, bubble rim |
| `w` | `#ffffff` | highlight, snow |
| `g` | `#1d6b3a` | leaf dark |
| `l` | `#3fb54a` | leaf |
| `m` | `#a6e85b` | lime, Aero green |
| `y` | `#f2d48a` | sand |
| `b` | `#c99a4e` | sand shade, wood |
| `c` | `#ff7a59` | coral, clownfish-like orange |
| `r` | `#e8384f` | red, lights |
| `k` | `#ffd23f` | gold, lights, sun |
| `p` | `#ff8fd0` | pink, petals, hearts |
| `v` | `#7b5cff` | violet, Halloween, accents |

### Pixel sprites are hand-authored strings

Store every seasonal sprite as an array of equal-length strings using the palette letters, plus a frame list
where animated. At load, build each frame into an offscreen canvas once. Never draw primitives (`arc`,
`fillRect` loops, gradients) for a seasonal item. If it is a thing, it is a sprite.

Two examples that set the bar. Match this level of care: a light source (top left), a single-colour outline
where it reads better, and no stray pixels.

```js
flake5: [
  "..w..",
  "w.w.w",
  ".www.",
  "w.w.w",
  "..w..",
],
bulb_r: [             // one Christmas light, lit: gold socket, red glass, white glint top left
  ".kk.",
  ".nn.",
  "rwrr",
  "rrrr",
  ".rr.",
],
```

Sizes: snow 1, 3 and 5 px, light bulbs 4×5, hearts and leaves 4–5 px, petals 3×2, confetti 1–2 px.
Keep the set small and good rather than large and uneven.

### What counts as slop, and must not appear

- On the pixel layer: soft glows, blurs, gradients, uneven pixel sizes, half-pixel offsets, scaled or rotated
  pixel art, alpha-faded pixel art, colours outside the palette, particles as plain squares (every particle
  is a sprite).
- On the Aero layer: muddy or grey gradients, highlights that disagree on the light direction, every object a
  plain blob with a radial gradient, over-blurred glow everywhere, more than two lens-flare spots, or random
  noise textures.
- Random scatter standing in for composition.
- Emoji, system fonts as graphics, or clip-art shapes.
- Too much at once. The menu must stay the clearest thing on screen.
- Anything traced or copied from the PS3 aquarium app, Windows Vista or 7 wallpapers, Nintendo or other
  games, or any existing sprite set. Every fish, plant and sprite is original to this page.

## The scene

Composition is fixed and hand-placed, not random. It's laid out back to front in a 1920 × 1080 design space,
and everything here is Aero:

1. **Water (WebGL):** a vertical gradient from bright sky-turquoise at the top to deeper aqua at the bottom,
   3–5 slow sunbeams slanting down from the top left, and a faint moving caustic shimmer. It's bright overall,
   not deep-sea dark. Night dimming still applies through the existing `night` uniform.
2. **Far layer (`#aq`):** soft, lighter, slightly hazy silhouettes of rocks and tall plants along the bottom
   third, in deep aqua, for depth.
3. **Mid layer (`#aq`):** two or three schools of small glossy fish (3–6 each) crossing slowly at different
   heights, and one or two larger fish alone. Each school keeps its formation and turns together at the screen
   edge with a smooth arc.
4. **Floor (`#aq`):** a warm sand strip with a soft-curved edge, a few glossy pebbles and shells, and lush
   plant clusters that sway smoothly.
5. **Bubbles (`#aq`):** two or three fixed bubble vents on the floor sending short columns of glossy bubbles
   in three sizes. They rise with a gentle sideways wobble and grow slightly near the surface.
6. **Surface:** a soft bright band at the top with a gentle shimmer (WebGL).

The seasonal pixel layer (`#px`) floats over all of this.

Keep the area behind the category row and the selected item calm: no large sprite parks behind the menu.
Fish may pass behind it, at reduced count there (a weighting, not a hard wall).

Draw the scene to suit how the menu is laid out on the 1920 × 1080 UI: the icon row sits near 30% of the
height and the item column near 22–35% of the width.

## Seasonal touches in 8-bit

This is the 8-bit part. The existing seasonal layer (`SEASON`, `mk()`, `drawFX()`) is drawn smoothly. Give
every season a pixel version on `#px`, made from sprites in the palette, and use it whenever decorations are
on and the style is 8-bit (the setting is below), over both the wave and the aquarium. Keep the season keys
and the month mapping as they are.

| Season key | 8-bit version |
|---|---|
| `snow` | flakes in three sizes drifting down |
| `xmas` | snow, plus a string of 4-colour lights (`r k l s`) across the top of the screen, blinking in a 3-step pattern |
| `hearts` | small pink and red hearts rising slowly |
| `sprouts` | little green shoots along the bottom that grow over 3 frames |
| `rain` | short pixel streaks with a 2-frame splash at the bottom |
| `petals` | 3×2 pink petals tumbling down on 2 frames |
| `sun` | a few 1-px gold glints blinking near the top left |
| `fireflies` | 1-px gold and lime points blinking on a stepped pattern |
| `haze` | sparse 1-px foam specks drifting sideways |
| `fall` | 4×4 leaves in coral and gold sinking slowly |
| `halloween` | a tiny pixel jack-o'-lantern at the bottom, two bats crossing the top, violet and gold embers rising |
| `birthday` | pixel confetti in five palette colours, sinking |

The smooth style (`#fx`, unchanged) stays available as `Smooth (original)`.

## Settings to add

Follow the existing `CHOICES` pattern and the 0-is-default convention, stored through `store`:

| Menu item (Settings) | Choices (index 0 first) | Stored key |
|---|---|---|
| Decoration style | `8-bit`, `Smooth (original)` | `decostyle` |
| Aquarium life | `Lively`, `Calm`, `Still water (no fish)` | `fish` |
| App icons | add a third choice: `Aero gloss` | `iconstyle` (existing) |

- **The aquarium is a theme, not a separate setting.** Add it to `THEMES` (around line 144) as
  `{n:'Frutiger Aero aquarium', aq:true}`, placed after `Classic blue`. Selecting it in Settings → Theme switches
  the whole screen to the aquarium. Every other theme keeps the wave and its colours exactly as now. Saved
  choices in `theme2` are indexes, so **add it at the end of `THEMES`** if inserting would shift SJ's saved
  theme, or migrate the saved index. Check how `theme2` is read before deciding.
- Every place that reads the theme has to handle `aq`: `gradient()` (the night dimming still applies, through
  the aquarium shader), the swatch in the theme picker (draw a small aqua-to-turquoise swatch with a white
  bubble), `contrast()` (the aquarium counts as a light background, so the icons get their light-background
  treatment), and `seasonNow()`, which returns `''` for fixed-colour themes today. With the aquarium, seasonal
  touches follow the **current calendar month**.
- `Background animation` (existing) off: draw one still frame of the aquarium, with no ticking.
- `Seasonal touches` (existing) keeps working with every theme, the aquarium included.
- **Aero gloss icons:** the existing glass glyphs take a stronger top shine, a faint aqua tint and a small
  reflection under each icon (a flipped, faded copy, 30% height). This applies to UI icons only: they're
  smooth, not pixel art.

## Sounds: an original Aero sound set

SJ wants new menu sounds. They must be **original**: designed for this page, not imitations of the PS3, Wii,
Xbox, iOS, Windows or any other product's sounds. Don't aim for "sounds like X". Aim for the brief below.

### Where they live

The page already makes its sounds in code (around line 310): `ac()`, `tone()`, `SFX` and `sfx(k)`, and the
intro chord around line 828. Keep that approach: **Web Audio only, no sound files, nothing loaded.**

### The brief: glass and water

The launcher is a bright, glossy aquarium, so the sounds are **clear glass and small water**: soft taps on
glass, tiny droplets, a bright bubble rising. They're light, clean, quiet and short. They sit under the TV's
own audio and never startle.

### Rules that keep it from being slop

- **One key for everything.** Every pitched sound uses notes from one scale: **E major pentatonic**
  (E, F♯, G♯, B, C♯), in octaves 5–7. The intro chord moves to that key too. Nothing is tuned by ear to
  "something nice", and nothing is random pitch, except a tiny ±3-cent variation on repeats so held keys
  don't sound robotic.
- **One instrument family.** Build a small voice, `glass(note, opts)`: two sine partials at a slightly
  inharmonic ratio (1 : 2.76, for a glassy bell), a 3–5 ms attack, an exponential decay, and a gentle high
  shelf so it's never harsh. Add a tiny filtered-noise click (1–3 ms, band-pass around 6–8 kHz) at the start,
  as the "tap". Make every pitched sound from this voice, with different notes, lengths and levels. Don't mix
  in square or sawtooth waves, and don't use arcade or retro chip sounds (the 8-bit look is for the seasonal
  decorations only, not the audio).
- **One shared space.** A single convolution reverb, its impulse generated once in code (0.6–0.9 s of
  decaying filtered noise), mixed low (about 12–18% wet). Every sound goes through it, so they all sound like
  they're in the same room.
- **One loudness plan.** Route everything through one master gain and a gentle compressor or limiter, so no
  sound clips. Levels relative to `ok`: move −10 dB, cat −6 dB, edge −8 dB, back −4 dB, open 0 dB.
- **Short.** Each UI sound is under 250 ms before the reverb tail, apart from `open` and `launch` (under
  500 ms) and the intro.
- **Fast held keys.** When a key is held and repeats every 180 ms, `move` must not pile up: cut the previous
  `move` voice when a new one starts.

### The sounds

| Event | Design |
|---|---|
| `move` (up and down) | one glass tap on B6, very short and quiet; alternate B6 and C♯7 on each step so scrolling has a gentle two-note rhythm |
| `cat` (left and right) | a slightly fuller tap: G♯5 with a soft octave above, plus a whisper of rising droplet |
| `edge` (end of a list) | a soft, muted, lower tap on E5 with the high partial filtered off, like tapping thick glass |
| `ok` / `open` | a rising two-note glass figure, E6 then B6, 60 ms apart, brighter tail |
| `back` | the reverse: B6 then F♯6, quieter, shorter |
| `launch` (opening an app) | a bubble: a quick upward pitch glide (sine, about 400 Hz to 1.6 kHz in 120 ms) with a glass tap on E7 at the top |
| `picker` (a settings list opens) | a soft swell of two notes, E6 and G♯6 together, faded in over 40 ms |
| `intro` | the existing intro moved into E major pentatonic: a slow, open chord built note by note in this glass voice, under 4 s |

### The setting

Change **Sounds** to three choices: `Aero (new)`, `Classic (current)` and `Off`. Store it under a new key,
`snd2`, so old saved values don't land on the wrong choice. Keep the current `SFX` as `Classic`, and update
`sfx()` and the intro check (they test `!S.snd`) to the new values.

### Approval

Add a sound board at the page hash `#sounds`. It needs one large button per event, with the number keys 1–8
also playing them, a "play all" button that plays each in order with a pause between, and a toggle between
Aero and Classic. **Stop and ask SJ to listen in Chrome (or on the TV) and approve before you go on.** Change
whatever he doesn't like, and keep within the rules above.

## Performance (a 1 GB TV)

- `#px` is 320 × 180: redraw it only on the 12 fps tick, and only while background animation is on.
- `#aq`: at most about 40 objects drawn per frame (fish, bubbles, plants). `Calm` halves the fish and bubbles,
  and `Still water` has no fish. If the TV is slow, draw `#aq` at half resolution and let CSS scale it: Aero
  is soft enough not to show it.
- Build all sprite and object canvases once at load. No per-frame `getImageData`, path building or string parsing.
- The Aero water shader is one fragment pass, cheap enough to replace the wave mesh, not add to it. When the
  aquarium is on, skip the wave mesh and particles entirely.
- Keep the page addition under about 45 KB. The APK must stay under the size gate (589,824 B).

## Steps, with stop points

1. **Aero objects.** Build the pre-rendered fish, bubbles, plants and sand pieces. Add a review sheet: when
   the page's hash is `#aquarium-parts`, show every object large on a plain mid-aqua ground, with its name.
   **Stop. Open it in Chrome, screenshot it and show SJ. Do not continue until he approves them.**
2. **Aero water.** Add the aquarium fragment shader and the aquarium theme entry. Screenshot it with an empty
   tank and show SJ.
3. **The scene.** Add the layers from "The scene", with smooth motion. Screenshot it at 1920 × 1080 with the
   menu over it, and show SJ.
4. **Seasonal in 8-bit.** Add the palette, the sprite parser and builder, and the `#px` canvas. Add a sheet at
   `#sprites` showing every sprite and frame at 8× on a neutral grid. **Stop and show SJ for approval.**
   Then add the pixel version of each season and screenshot `snow`, `xmas`, `halloween` and `fall` (choose
   those months in Theme) over a wave theme, and with the aquarium theme on a
   machine whose clock is set to those months, or with a temporary month override for the screenshot.
5. **Sounds.** Build the Aero sound set and the `#sounds` board from "Sounds". **Stop for SJ to listen and
   approve.**
6. **Settings and Aero gloss icons.** Add the settings rows, then check every choice in Chrome with the
   keyboard: arrows, Enter, Escape.
7. **Check:**
   - No console errors.
   - Switching background, style and life updates at once.
   - A browser zoom of 300% still shows crisp square pixels.
   - Only palette colours appear in a screenshot of a sprite area. Sample a few pixels to check.
8. **On the TV:** build and install with `launcher/build-and-install.sh` (TV_HOST is SJ's TV) and watch for
   stutter. If it stutters, lower the tick or the counts before anything else.
9. **Docs and commit:** update `docs/xmb-home.md` (the new settings, one line on the style), and commit on
   `xmb-home` with the title `Launcher: Frutiger Aero aquarium background, 8-bit seasonal decorations and Aero sounds`. Don't push
   unless SJ says so.

## Done means

- The aquarium reads as one glossy 2000s piece, with the seasonal touches as crisp pixel art in front of it.
  No Aero object is pixelated, and no pixel sprite is blurred or off-palette.
- The menu stays the clearest thing on screen.
- The aquarium is chosen in Settings → Theme like any other theme, and every other theme looks exactly as before.
- Every existing setting still works, with every theme.
- It runs smoothly on SJ's TV.
- The sounds are original, in one key, one glass voice and one room, never clipping or piling up on held keys.
- SJ approved the aquarium parts at step 1, the scene at step 3, the sprites at step 4 and the sounds at step 5.
