# Phone Cam design system

Material 3 structure for the Jetpack Compose app. Open `index.html` (style guide, Dev Mode, Copy as prompt) and `concept.html` (screen concepts) in a browser, no build needed. `?dir=console|lens|tally&theme=light|dark` picks a direction from the URL.

## Files

- `styles.css`: the token layer (`:root` variables) and component classes. Single source of styles.
- `index.html`: foundations + every Material 3 component with variants and states, plus the Phone Cam extensions (status pill, address block, preview controls, service notification).
- `concept.html`: Home (live, waiting, stopped), Settings, First launch, notification + snackbar, landscape 800 x 360 dp.
- `icons.html`: the SVG icon sprite (Material Symbols Outlined style). `index.html` and `concept.html` embed a copy.
- `theme.js`: light/dark and direction switch shared by the pages.
- `review.md`: design critique, accessibility and UX copy review, and what was changed.

## Tokens

- Colour roles are generated with Google's `material-color-utilities` (HCT, SchemeTonalSpot / SchemeFidelity) from a seed, so they map 1:1 to Compose `ColorScheme` fields (`--on-primary-container` -> `onPrimaryContainer`). Never edit them by hand: change the seed and regenerate.
- `--live*` and `--wait*` are status "custom colors" harmonised to the seed. They stay fixed under Android dynamic color, because their meaning (live / waiting) must not change with the wallpaper.
- `--video-*` is camera chrome: controls on the picture use a fixed dark scrim and white, in every theme.

## Extending

- New token: add it to the right group in `styles.css` `:root` (and to each direction block if it varies), reference it by name, never inline a value.
- New component: a class block in `styles.css` built only from tokens, a `<section id="key">` in `index.html`, and a `SPECS.key` entry (Dev Mode and Copy as prompt pick it up).
- New direction: generate its colour blocks from a seed, add a `:root[data-dir="name"]` block for shape/density, add it to the `dirSel` lists.
- In Compose, the theme lives in `ui/theme/` (`Color.kt`, `Theme.kt`, `Type.kt`, `Shape.kt`); components use `MaterialTheme.colorScheme.*`, never raw colours.
