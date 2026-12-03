# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack
Next.js (App Router, TypeScript, Tailwind CSS) + Leaflet, deployed on Vercel free (Hobby) tier with stateless serverless API routes, browser `localStorage` for user medication caching, and no server-side database.

## Users
Personal and family users in Israel managing one or more recurring or urgent medications who want to find a single nearby Super-Pharm or Maccabi Pharm branch with their entire list in stock—or, if no single branch has everything, see how to split the errand across nearby branches with exact per-medication availability.

## Product Purpose
Provide a Hebrew-first (RTL) multi-medication availability lookup across nearby Super-Pharm (סופר-פארם) and Maccabi Pharm (מכבי פארם) branches on an interactive map paired with a distance-sorted list. Users define medications in strict, unambiguous terms (e.g., brand/active ingredient, form such as vial/pen/tablets, and strength/volume such as `Humalog lispro vial 10ml` rather than generic `insulin`), save them locally in their browser for repeat visits, and check live multi-item stock in one action—prioritizing one-stop full-match branches and automatically surfacing split-order options with clear per-medication indicators when no single nearby branch has everything.

## Positioning
Multi-medication live basket lookup and automatic split-order finder across both Super-Pharm and Maccabi Pharm, backed by strict cross-store medication definitions, browser-cached personal medication lists, and strictly live unauthenticated public endpoints with zero mock fallbacks and zero server-side database.

## Operating Context
- Mobile-first Hebrew (RTL) responsive web utility used on the go on phones and at home on desktop browsers.
- Deployed statelessly on the Vercel free (Hobby) tier with Next.js serverless API routes acting as thin live proxies (handling CORS and upstream request formatting).
- User's saved medication cabinet (strict definitions + confirmed Super-Pharm `superposID` and Maccabi `largo_code` pairings) is cached client-side in browser `localStorage` for zero-friction future visits.
- Live unauthenticated public upstream endpoints verified during planning:
  - Super-Pharm (`spinventoryapp.super-pharm.co.il/api/InventoryCheck/*`): medication search, address autocomplete, and single-call multi-SKU batch inventory checks (`CheckInventoryV2` accepting an array of `SuperPosids`).
  - Maccabi Pharm (`serguide.maccabi4u.co.il`): English-indexed medication catalog search and single-call multi-drug CBS city-code filtered branch stock checks (`GetSearchPageSearch` accepting comma-separated `largo` codes, plus generic substitutes).
  - Israeli CBS settlements dataset (`data.gov.il`, resource `5c78e9fa-c2e2-4771-93ff-7f400a12f7ba`) for resolving Hebrew city names to CBS city codes.
  - OpenStreetMap Nominatim for reverse geocoding browser GPS coordinates.
  - Optional Google Places API (New) via `GOOGLE_MAPS_API_KEY` to enrich Maccabi Pharm branches with exact weekly opening hours and live open/closed status (cached 7 days in browser `localStorage` to stay within the 1,000 free calls/month tier).
- Does not bypass authentication, CAPTCHAs, or anti-bot challenges.

## Capabilities and Constraints
- Multi-medication basket: input and check several medications together in one query to find branches carrying all of them in stock.
- Automatic order splitting: when no single nearby branch carries all requested medications, surface a recommended minimal split across nearby branches plus partial-match stores with explicit per-medication status indicators showing exactly which medications exist at each branch.
- Strict medication definition & cross-store matching: users can specify precise attributes (brand/active ingredient, delivery form like vial/pen/tablets, strength/volume like `10ml` / `500mg`) to accurately filter and lock matching items across Super-Pharm and Maccabi Pharm catalogs.
- Client-side caching: persist the user's defined medications (and their confirmed per-chain IDs) in `localStorage` so repeat visits require only toggling needed items and running a live check.
- Interactive map (Leaflet + OpenStreetMap/Carto tiles, zero paid map API keys) paired with a distance-sorted branch list using browser geolocation or Hebrew address/city search.
- Strict no-fallback policy: live unauthenticated public endpoints only; upstream failures, timeouts, or unmatched medications must be surfaced honestly per chain and per item rather than substituting mock or cached-seed inventory.
- Stateless deployment on Vercel free tier with no server-side database.

## Brand Commitments
- **Name:** פארם-רדאר (PharmRadar)
- **Tagline:** סריקת מלאי חיה בסופר-פארם ומכבי פארם
- **Emblem:** Concentric compass-ring radar mark (`src/components/BrandMark.tsx`, `src/app/icon.svg`) in forest-pine (`#163B2D`) and course-plum (`#8E1F6B`).

## Evidence on Hand
- Live unauthenticated public endpoints for Super-Pharm (verified multi-SKU `SuperPosids` batch array), Maccabi Pharm (verified comma-separated `largo` batch queries and `Humalog` catalog matching), `data.gov.il` CBS settlements, and OpenStreetMap Nominatim have been probed and verified.
- Greenfield workspace (`C:\Projects\Pharm` has no existing app code, brand assets, or copy yet). Future work must not fabricate stock data, branch hours, testimonials, or official affiliation with Super-Pharm or Maccabi Healthcare Services.

## Product Principles
- **One-stop first, honest split second:** Prioritize nearby branches carrying every requested medication; when none fit, immediately guide the user through the cleanest partial/split pickup with zero ambiguity about what is in stock where.
- **Strict definitions, effortless repeat runs:** Let the user define a medication precisely once, lock its cross-chain catalog match, and cache it locally for instant future checks.
- **Truthful live data only:** Always reflect real upstream pharmacy responses—including explicit per-chain errors or unmapped items—never synthetic fallback stock.
- **Hebrew-first clarity on the go:** Default to natural Hebrew (RTL) workflows designed for one-handed mobile scanning while transparently handling English clinical terms and catalogs.
- **Stateless simplicity:** Stay deployable on Vercel's free tier with zero server-side database and zero paid external API keys.
