# GC Camera Films v1.16-alpha13 — film handling console

Version code 33, unchanged filmTrial package. Follow-up to the optical finder and exposure LCD; no renderer, negative-format, database or firmware changes.

* Right-hand film handling panels share square charcoal instrument surfaces, warm amber highlights, fixed back/close and confirmation controls, and a scrollable content register. Roll loading, active roll, archive, development/pause, contact sheet, recovery, storage, backup and deletion use this shared shell. Actual exposure/development counts drive the 36-frame register; unopened rolls still contain no image preview.
* Stock category filtering and saved recipe actions, renaming and deletion use the same shell. System document/share pickers and the full-screen negative viewer remain unchanged.
* Manual advance is adjacent to the film cartridge, with a 42dp lever, a larger ridged icon and distinct READY/WIND/WAIT states. It remains hidden for automatic advance; original advance guards and haptic feedback are unchanged.
* Finish early now requires explicit confirmation; storage maintenance is separated from shooting and lab actions. Destructive negative cleanup remains restricted to developed rolls.

Host tests: 9 static layout/resources checks (including film lever and shared roll menus), 5 schema and 5 model checks, 16 safety and 36 finder geometry cases. Android SDK and GC2 are unavailable here: verify Android compilation, scrolling/pinned actions and keyboard behavior, category/recipe operations, roll lock and loading, auto/manual advance, early finish, archive/development and retained-negative cleanup (only on expendable backed-up data). Existing roll data and app installation must be preserved with an in-place APK update.
