# GC Camera Films v1.16-alpha11 — gap-free exposure LCD

Version code 31. App-only update, same filmTrial package.
User's alpha10 on-device screenshot showed a large blank area between the LCD and the mode keys. The exposure-only LCD now fills the available rail height whenever the wheel is not needed; the inactive wheel is GONE rather than INVISIBLE. In adjustable modes the LCD and visible wheel share the available space at a 7:3 ratio. Manual advance keeps its own control and continues to take its measured space. Film cartridge, mode/FN/MENU keys, both LCD palettes and the optical-style HUD remain unchanged.

Host tests cover nominal 360dp panel geometry with/without wheel and with/without manual advance, plus unchanged roll safety/schema/model checks. Actual Android build and GC2 testing remain pending. Verify Auto reaches the mode keys, switching to adjustable modes brings back a usable wheel, and manual advance remains accessible.
