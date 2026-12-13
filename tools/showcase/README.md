# Showcase capture scripts (Windows)

Used for the shots in `showcase/shots/` (13 December 2026). Run the showcase server and client first
(`./gradlew :neoforge:runCompatServer` and `./gradlew :neoforge:runCompatClient -PjoinServer=localhost:25565` in
`mc/1.21.1`, see `showcase/README.md`).

| Script | What it does |
|---|---|
| `capture.ps1 <out.png>` | Saves the game window's inner area (no title bar) as a PNG |
| `record.ps1 <dir> <seconds>` | Saves the game window as numbered PNG frames, 8 per second |
| `sheet.py <dir> <out.png> <step>` | Contact sheet of every n-th frame, to pick a GIF's start and end |
| `makegif.py <dir> <out.gif> <width>` | Builds the GIF from the frames; edit `segments` for the cut (Pillow) |
| `arrange.ps1 -pat <title> -x: -y: -w: -h:` | Moves and sizes a window by its title (negative numbers need the `-x:-1920` form) |
| `capscreen.ps1 -out <png> -x: -y: -w: -h:` | Saves any screen rectangle (for the two-window shot 7) |

Run `.ps1` files with `powershell -NoProfile -ExecutionPolicy Bypass -File <script> …` and `.py` files with `py -3`.
Tips: in-game, map "use" to a key (`key_key.use:key.keyboard.r` in `options.txt`), because mouse clicks also turn the
camera; set `broadcast-rcon-to-ops=false` so console commands don't show in an op's chat.
