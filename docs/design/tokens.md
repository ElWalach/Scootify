# Design tokens (from Figma kit `5:3` + brand book)

Source of truth for the Tailwind v4 theme (`@theme` block in `frontend/src/index.css`). Values were read from the Figma component kit
(`screens/00-kit-components.png`); the brand-book palette (`screens/00-brand-colors-type-logo.png`) is close but the
**kit values win** because the screens were built from them.

## Colors

| Token            | Hex       | Use                                                                 |
|------------------|-----------|---------------------------------------------------------------------|
| `brand`          | `#4B0F1F` | Bordowy – primary: logo, headings, primary CTA, admin sidebar, hero |
| `brand-2`        | `#6E1A30` | Bordowy 2 – hover/active of brand, sidebar active item              |
| `accent`         | `#F9A27B` | Brzoskwiniowy – accent CTA ("Znajdź hulajnogę"), logo "OO", selected pin, low-battery pin |
| `ink`            | `#1F1F1F` | Grafitowy – text, dark button, footer, service-app dark theme       |
| `surface`        | `#F4F3F2` | Jasny szary – section backgrounds                                   |
| `line`           | `#E0E0E0` | Borders, separators, disabled                                       |
| `white`          | `#FFFFFF` | Cards, inputs                                                       |
| `map`            | `#ECE9E4` | Map placeholder background                                          |
| `success-bg/fg`  | `#E3F3E6` / `#2A7549` | Status "Dostępna", confirmations (fg darkened from Figma `#2E7D4F`: AA on bg) |
| `danger-bg/fg`   | `#FCE8E6` / `#C0392B` | Form errors, faults, status "W serwisie", delete        |
| `info-bg/fg`     | `#E5EDFB` / `#2F5DA8` | Status "W użyciu", info messages                        |
| `warning-bg/fg`  | `#FFE3D3` / `#A64D25` | Low battery, out of zone, status "Do naładowania" (fg darkened from Figma `#B4572B`: 3.96:1 on bg, now 4.63:1) |
| `muted`          | `#666666` | Secondary text (captions, placeholders) – WCAG AA on white, surface, map and tinted badge bg (darkened from Figma `#6B6B6B`: 4.36–4.40:1 on map/warning-bg) |

Status badge mapping (scooter `status`):
`dostepna` → success · `zarezerwowana` → accent/brand outline · `w_uzyciu` → info · `do_naladowania` → warning · `w_serwisie` → danger.

## Typography

- **Raleway** (headings, brand): H1 ExtraBold 48 · H2 Bold 32 · H3 SemiBold 20 · Body Regular 16 · Caption Medium 12.
- **Inter** (UI & numbers): UI SemiBold 16 · Data SemiBold 20 (`1 200 · 74% · 10,40 zł`) · Body UI Regular 14 · Label Medium 12 · Table Regular 13.
- Load both from Google Fonts (`Raleway:wght@400;500;600;700;800`, `Inter:wght@400;500;600`).
- Numbers use Polish formatting: `10,40 zł`, `2,4 km`, thousands separated by a space (`Intl.NumberFormat('pl-PL')`).

## Shape & spacing

- Radius: buttons/inputs 8px, cards 16px, chips/badges full, map card 24px.
- Buttons (height 44 desktop/mobile): `primary` (brand bg, white text), `outline` (white bg, brand border+text),
  `accent` (accent bg, brand text), `ghost` (text only), `dark` (ink bg, white text).
- Card: white, 1px `line` border, radius 16, padding 24.
- Layout widths: guest/admin desktop frames are 1440px (content container ~1200px, 120px side padding);
  client/service mobile frames are 390×844 (20px side padding). Must work from 360px.

## Icons

Line icons, 1.5–2px stroke (kit row "IKONY"). Use **lucide-react** – names map 1:1 to the kit:
map-pin, battery, wallet, user, clock, triangle-alert, scan, wrench, map, list, house, chart-line, users,
sliders-horizontal, camera, bell, search, plus, zap, (scooter: custom SVG or `bike`), lock-open, volume-2, truck,
check, chevron-right/left, x, pencil, ban, navigation, filter, log-out, circle-help, mail, shield, menu.

## Navigation patterns (kit "MAPA I NAWIGACJA")

- Guest: top bar – logo · Jak to działa · Cennik · Mapa · FAQ · Kontakt · "Zaloguj się" (ghost) · "Załóż konto" (primary).
- Client: white bottom tab bar – Mapa · Przejazdy · Portfel · Profil.
- Service: dark (`ink`) bottom tab bar – Mapa · Zadania · Skanuj · Naprawy.
- Admin: brand-colored left sidebar (logo inverted) – Dashboard · Flota · Wypożyczenia · Zgłoszenia · Użytkownicy ·
  Cennik i usługi · Ustawienia; user card at the bottom (accent avatar).

## Map pins

Round 32px pins: brand circle + white scooter icon (available), accent circle + battery icon (low battery),
ink circle + alert icon (fault), selected = 44px accent ring with brand icon. Zones: green translucent polygons
(`#E3F3E6`, parking), streets white, water `#CFE0F5`. Real map: Leaflet + OpenStreetMap tiles.
