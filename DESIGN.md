---
name: פארם-רדאר (PharmRadar)
description: Orienteering Map & Legend RTL visual system for live multi-medication pharmacy stock lookup and split-order routing across Super-Pharm and Maccabi Pharm.
colors:
  pine-deep: "#163B2D"
  pine-elevated: "#214E3D"
  pine-border: "#0E281E"
  pine-ink-muted: "#C7DDD0"
  course-plum: "#8E1F6B"
  course-plum-hover: "#741757"
  course-plum-soft: "#F9EFF6"
  map-canvas: "#FAFAF8"
  surface-white: "#FFFFFF"
  legend-sage: "#EEF3EF"
  hairline: "#DCE4DF"
  hairline-strong: "#C8D6CE"
  scrollbar-thumb: "#9DB2A5"
  ink-primary: "#18221D"
  ink-muted: "#4A5A52"
  chain-super-pharm: "#0D7A66"
  chain-maccabi: "#1D4ED8"
  stock-ok: "#15803D"
  stock-ok-bg: "#ECFDF5"
  stock-low: "#B45309"
  stock-low-bg: "#FFFBEB"
  stock-out: "#B91C1C"
  stock-out-bg: "#FEF2F2"
typography:
  headline:
    fontFamily: "Heebo, sans-serif"
    fontSize: "1.25rem"
    fontWeight: 800
    lineHeight: 1.25
    letterSpacing: "-0.015em"
  title:
    fontFamily: "Heebo, sans-serif"
    fontSize: "1rem"
    fontWeight: 800
    lineHeight: 1.35
  body:
    fontFamily: "Heebo, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.5
  label:
    fontFamily: "Heebo, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 700
    lineHeight: 1.3
  micro-label:
    fontFamily: "Heebo, sans-serif"
    fontSize: "0.6875rem"
    fontWeight: 700
    lineHeight: 1.25
  micro-badge:
    fontFamily: "Heebo, sans-serif"
    fontSize: "0.625rem"
    fontWeight: 700
    lineHeight: 1.2
  metric:
    fontFamily: "Heebo, sans-serif"
    fontSize: "1.125rem"
    fontWeight: 800
    lineHeight: 1.1
    fontFeature: "tnum"
rounded:
  sm: "4px"
  md: "6px"
  full: "9999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "24px"
components:
  button-primary:
    backgroundColor: "{colors.course-plum}"
    textColor: "{colors.surface-white}"
    rounded: "{rounded.sm}"
    padding: "6px 14px"
  button-primary-hover:
    backgroundColor: "{colors.course-plum-hover}"
  button-nav:
    backgroundColor: "{colors.pine-deep}"
    textColor: "{colors.surface-white}"
    rounded: "{rounded.sm}"
    padding: "4px 10px"
  control-badge:
    backgroundColor: "{colors.surface-white}"
    textColor: "{colors.course-plum}"
    rounded: "{rounded.full}"
    size: "28px"
  control-badge-active:
    backgroundColor: "{colors.course-plum}"
    textColor: "{colors.surface-white}"
---

# Design System: פארם-רדאר (PharmRadar)

## Overview

**Creative North Star: "The Orienteering Control Sheet & Map Legend"**

Built for fast, one-handed Hebrew (RTL) medication runs in Israel, the system borrows the discipline of an ISOM orienteering map and control-description sheet without becoming a visual costume. A deep forest-pine command header (`#163B2D`) holds the saved medication cabinet and location selector, a pale-sage legend strip (`#EEF3EF`) exposes chain filters and live upstream counts, and a map-white canvas (`#FAFAF8`) pairs numbered course-plum control circles (`#8E1F6B`) in the branch list directly with matching numbered markers and split-route legs on the interactive map.

**Key Characteristics:**
- High-contrast outdoor readability with crisp hairline borders instead of decorative drop shadows.
- Course-plum (`#8E1F6B`) reserved strictly for primary actions, active selections, ISOM control circles, and split-order course lines.
- Tabular numerals (`font-variant-numeric: tabular-nums`) across all distances, branch counts, and closing times.
- Zero synthetic stock indicators—upstream errors and unmapped items appear transparently in-place.

## Colors

The palette pairs restrained natural map neutrals with high-contrast forest pine, course plum, and strict semantic stock colors.

### Primary
- **Deep Forest Pine** (`#163B2D`): Sticky header shell, primary Waze action buttons, and active filter toggles. Secondary text on pine uses **Tinted Pine Sage** (`#C7DDD0`) for ≥4.5:1 contrast.
- **Course Plum** (`#8E1F6B`): Primary `"בדוק מלאי"` CTA, ISOM control circle rings/fills, split-order route polylines, text selection, and keyboard focus rings (`#741757` on hover).

### Secondary
- **Super-Pharm Teal** (`#0D7A66`) and **Maccabi Blue** (`#1D4ED8`): Strictly reserved for chain badges and map marker accents so users distinguish chains at a glance.

### Tertiary
- **Stock Green** (`#15803D` on `#ECFDF5`), **Limited Ochre** (`#B45309` on `#FFFBEB`), and **Out-of-Stock Crimson** (`#B91C1C` on `#FEF2F2`): Reserved exclusively for per-medication stock status pills and upstream chain error banners.

### Neutral
- **Map Canvas** (`#FAFAF8`), **Pure White** (`#FFFFFF`), **Legend Sage** (`#EEF3EF`), **Hairline** (`#DCE4DF` / `#C8D6CE`), **Forest Ink** (`#18221D`), and **Muted Pine Ink** (`#4A5A52`).

**The Course-Plum Rule.** Course plum (`#8E1F6B`) marks only the active trip, selected branch, split-route stops, and primary action—never decorative headers or static badges.

## Typography

**Body & UI Font:** `Heebo` bundled directly as TrueType resources (`app/src/main/res/font/heebo_*.ttf`, weights 400–800) via `HeeboFontFamily` for both Hebrew (`hebrew`) and English drug terminology (`latin`).

### Hierarchy
- **Headline** (`800`, `1.25rem`, line-height `1.25`, tracking `-0.015em`): Application title (`פארם-רדאר`).
- **Title** (`800`, `1rem`, line-height `1.35`): Drawer headings, split-route heading, and branch names.
- **Body** (`400`, `0.875rem`, line-height `1.5`): Branch addresses, helper text, and empty-state guidance.
- **Label** (`700`, `0.75rem`, line-height `1.3`): Medication cabinet chips, filter buttons, stock pills, and legend telemetry.
- **Metric** (`800`, `1.125rem`, `tabular-nums`): Branch distances (`180 מ׳`, `1.4 ק״מ`) and control numbers.

**The Tabular Measurement Rule.** Every distance, branch count, Largo code, and closing time uses `tabular-nums` so rows align vertically during rapid scanning.

## Layout

- **Phone (`< 840dp`):** Single-column flow with pinned forest-pine cabinet header, compact sage legend strip (`רשימה` / `מפה` switcher), optional split-order card, and full-width hairline-separated branch rows (`LazyColumn`) or full-screen `osmdroid` map.
- **Tablet (`>= 840dp`):** Synchronized 50/50 split (scrollable branch list on RTL start, `osmdroid` map on RTL end) separated by a `1dp` `#C8D6CE` hairline.

## Elevation & Depth

Surfaces are flat by default and separated by crisp `1dp`–`2dp` hairlines (`#DCE4DF` and `#C8D6CE`). Elevation shadow appears only on floating overlays (`ModalBottomSheet` drawers and the floating selected-branch card on the map).

**The Hairline-Over-Shadow Rule.** List rows and split-stop panels rely on structural `1dp` borders rather than stacked drop-shadow cards.

## Shapes

Compact architectural corners (`4dp` for buttons, chips, and inputs; `6dp` for the floating map card; `CircleShape` strictly for numbered ISOM control badges and map pins).

## Components

### Buttons
- **Primary (`בדוק מלאי`, `שמור לארון התרופות`):** `#8E1F6B` fill, white `800`-weight text, `4px` radius, `6px 14px` padding; `#741757` hover.
- **Navigation (`Waze`):** `#163B2D` fill, white bold text, `4px` radius; `#214E3D` hover.
- **Secondary (`חיוג`, `מפות`):** `#FFFFFF` fill, `1px` `#C8D6CE` or `#163B2D` border, `#EEF3EF` hover.

### ISOM Control Badge
- **Style:** `28px` circular badge with `2px` `#8E1F6B` border. White fill + plum numeral at rest; solid `#8E1F6B` fill + white numeral when selected or assigned as a split-order stop.

### Per-Medication Stock Chips
- Compact `4dp`-radius bordered pills displaying a Material vector icon (`Check`, `WarningAmber`, `Close`, `Remove`), the medication label, and explicit status (`במלאי`, `מלאי מוגבל`, `אזל`, `לא ממופה ברשת`).

### Inputs & Selects
- `#FAFAF8` fill, `1dp` `#C8D6CE` border, `4dp` radius, `#18221D` text, `#8E1F6B` cursor.

## Do's and Don'ts

### Do:
- **Do** keep `tnum` (`fontFeatureSettings = "tnum"`) on every distance, count, and timestamp.
- **Do** pair every branch row's control number with its corresponding `osmdroid` map marker.
- **Do** display explicit per-chain errors and unmapped medication indicators honestly.

### Don't:
- **Don't** add marketing hero sections, eyebrow kickers above headings, or decorative blur/gradient text.
- **Don't** wrap list items in nested shadowed cards; use crisp hairline dividers on `#FAFAF8`.
- **Don't** substitute unicode emoji icons for vector icons or fabricate fallback stock data.
