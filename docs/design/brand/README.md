# Scootify logo

## Source

- Figma page `05 · Dokumentacja`, logo section. The logo was exported as SVG with the text outlined to paths.
- `logo-sheet.svg`: the full Figma "Logo" section export (1792×1210) with the wordmarks, app icon, monochrome, clear-space and misuse examples. It is the reference source; the two files below are the normalised wordmarks.
- `logo-primary.svg`: for light backgrounds. `logo-negative.svg`: for the brand (bordo) background.
- App icon: `frontend/public/favicon.svg` is built from the sheet's dark app icon (bordo rounded square, two accent rings; 180×180 with rx 43.2). It uses the hex values `#4B0F1F` and `#F9A27B` because favicons cannot use Tailwind tokens.
- The exports had offset viewBoxes (`3340 470 …`, `4180 470 …`). The paths were translated so each viewBox starts at `0 0`, and cropped tightly to the drawing, including the outer stroke of the rings. Coordinates are otherwise unchanged. The aspect ratio is preserved (about 6.77 : 1).
- The frontend component `frontend/src/components/ui/Logo.tsx` contains the same path data, so both must be updated together.

## Structure

Each file has six paths, in this order:

1. "S" and "C" outlines (one path, filled).
2. First "O": outer ring (stroke).
3. First "O": inner ring (stroke).
4. Second "O": outer ring (stroke).
5. Second "O": inner ring (stroke).
6. "TIFY" outline (filled).

No `<text>` and no web font is used.

## Colours

| Role                | Primary (light background) | Negative (bordo background) |
| ------------------- | -------------------------- | --------------------------- |
| Letters "SC", "TIFY" | `#5A0F1E` (bordo)          | `#FFFFFF`                   |
| Outer O rings       | `#5A0F1E`                  | `#FFB27D` (accent)          |
| Inner O rings       | `#FFB27D` (accent)         | `#FFFFFF`                   |

Brand-book hexes vs kit tokens: `docs/design/tokens.md` maps the brand-book values `#5A0F1E` / `#FFB27D` to the kit tokens `brand` `#4B0F1F` and `accent` `#F9A27B`. The kit values win, because the screens were built from them. The component uses the Tailwind tokens (`text-brand`, `text-ink`, `text-white`, `stroke-accent`, `stroke-current`, `stroke-white`) and never raw hex.

## Variants in the component

| `variant`  | Background        | Letters and outer rings | Inner rings |
| ---------- | ----------------- | ----------------------- | ----------- |
| `brand`    | light             | `text-brand` (primary)  | `accent`    |
| `dark`     | light             | `text-ink` (primary)    | `accent`    |
| `inverse`  | bordo (sidebar)   | `text-white` letters; outer rings `accent` | `white` |

## Clear space and size

- Minimum clear space on every side equals the height of the letter O (about 0.98 of the logo height, about 89 units in the 90.7-unit viewBox).
- Clear space is not baked into the SVG or the component. Leave it to the layout (margins or padding) around the logo.
- Default size in the component is `h-6 w-auto`. Callers set the height with `className`; the width follows the aspect ratio.

## Do not

From the Figma logo page: "Niedozwolone: zmiana kolorów, deformacja, obrót, niski kontrast". Translated: do not change the colours, distort, rotate, or place the logo on low-contrast backgrounds.

## Regenerating

These files were produced by translating absolute path coordinates by the bbox origin and writing the bbox (with half the stroke width added on each side) as the viewBox. Use the same procedure if the Figma export changes.
