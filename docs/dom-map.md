# DOM map of the Vinted mobile website

Recorded on 2026-12-01 against a Vinted EU site, **signed out**, with Playwright Chromium emulating
a Pixel 7 (mobile UA, 412 px wide). Signed-in screens (inbox, conversation, sell form, own
profile, favourites, notifications, checkout, settings) still need a pass on a real device with
`chrome://inspect`. Add them to the "To map" section when done.

Selectors rely on `data-testid` wherever possible. Class names are CSS-module hashes
(`x9-_ia_l-header__main`, `_79pw-q_site`) and change between deploys; never use them. The
exceptions are the design-system classes `web_ui__*` and the utility classes `u-*`, which are stable.

## Platform

- **Framework:** Next.js App Router with React Server Components (React 19). There is no
  `#__next` and no `__NEXT_DATA__`. Assets come from `marketplace-web-assets.vinted.com/_next/static/`.
- **Navigation:** a tap on a feed item, header search or category does a **full document load**.
  (A `window` marker did not survive the navigation, and `onPageStarted`/`onPageCommitVisible`
  fire.) Some in-page state (filters, tabs, pagination) uses the history API, which is why
  `doUpdateVisitedHistory` also re-injects.
- **Server-rendered:** header, search bar, category chips, feed/catalog grid, item page body.
  The client adds OneTrust, ad slots, the app banner and "load more".
- **Theme:** the stylesheet ships a full `[data-theme=dark]` override of its RGB-triplet tokens
  (`--greyscale-level-1…6`, `--primary-*`, `--success-*`, …). The server never sets it: no cookie
  or `Sec-CH-Prefers-Color-Scheme` support was found. Setting `data-theme="dark"` on `<html>`
  gives a complete dark UI, and React leaves the attribute alone.
  Light: page `#FFFFFF`, primary `rgb(0,119,130)`. Dark: page `rgb(23,28,28)`, primary `rgb(68,157,169)`.
- **Consent:** OneTrust (`cdn.cookielaw.org`). The banner is `#onetrust-banner-sdk` inside
  `#onetrust-consent-sdk`, with these buttons: `#onetrust-accept-btn-handler` (accept all),
  `#onetrust-reject-all-handler` ("Notwendige auswählen" = necessary only) and
  `#onetrust-pc-btn-handler` (preferences). Once answered, the `OptanonAlertBoxClosed` cookie is set
  (readable from JS).
- **Bot protection:** DataDome, `script#data-dome-script`, `dd.vinted.lt/js`, plus random-named
  first-party scripts (`k7v3q2.vinted.com/*.js`, `fdde0be2.svc.vinted.com`). Never block these.
- **Ad-block bait:** `div[data-testid=ads-banner].ads-banner`, 1×1 px and absolutely positioned.
  Do **not** hide it.

## Hosts contacted (signed out)

| Host | What | Action |
|---|---|---|
| `www.vinted.<market>`, `api.vinted.<market>`, `api.edge.vinted.<market>`, `core.vinted.<market>` | site + API | keep |
| `marketplace-web-assets.vinted.com`, `static-assets.vinted.com`, `images1.vinted.net` | assets, photos | keep |
| `dd.vinted.lt`, `k7v3q2.vinted.com`, `fdde0be2.svc.vinted.com` | DataDome / anti-bot | **keep** |
| `cdn.cookielaw.org`, `geolocation.onetrust.com`, `privacyportal-eu.onetrust.com` | OneTrust consent | keep (answered in-app) |
| `metrics-ingress-web.svc.vinted.com` | `POST /v1/metrics` pings (~30 per page) | blocked |
| `metrics.vinted.lt` | `/web/v4` events, `/web/*cchd_config` (anti-bot config; login waits on it) | **keep** |
| `logs-ingress.svc.vinted.com` | `POST /api/v3/sync-public` client logs | blocked |
| `conn-check.icg-in.com` | third-party `POST /connectioncheck` | blocked |
| `pagead2.googlesyndication.com` | ads | blocked |
| `connect.facebook.net`, `appleid.cdn-apple.com` | social sign-in SDKs (auth pages only) | facebook blocked; Apple kept |

## JSON endpoints the site uses (signed in)

The site sends these with `X-CSRF-Token` (from the page's `CSRF_TOKEN`), `X-Anon-Id` (the
`anon_id` cookie), `Locale`, `Platform: web` and `x-next-app: marketplace-web`, over HTTP/2 with
the browser's client hints. inject.js captures the set from the site's own unread-count requests
and `WebFetch.java` replays it from a WebView, so the app's requests match the site's. Recorded 2026-12-14.

| Endpoint | Returns | Used for |
|---|---|---|
| `api.vinted.X/messaging/main/users/unread_count` | `{"unread_count":N}` | Inbox badge, session check |
| `api.vinted.X/inbox-notifications/v1/notifications/unread_count` | `{"count":N}` | Inbox badge |
| `api.vinted.X/inbox-notifications/v1/notifications?page=1&per_page=20` | `notifications[]`: `id, body, link, small_photo_url, photo_type, updated_at, entry_type, is_read, subject_id` | system notifications |
| `www.vinted.X/api/v2/inbox?page=1&per_page=20` | `conversations[]` (`id, unread, updated_at, description, opposite_user.login`) | message notifications |
| `www.vinted.X/api/v2/users/current` | the signed-in user (`id, login, path, photo`, ...) | Profile tab |

## Shared chrome (every page)

| Element | Selector | Notes |
|---|---|---|
| Sticky header wrapper | `.js-header` (position: sticky) | already sticky; contains header + search |
| Header bar | `header` (first one) | logo, burger |
| Logo | `[data-testid=header-logo-id]` | |
| Log-in / sign-up | `[data-testid=header--login-button]` | keep (only entry point when signed out) |
| Sell button | `[data-testid=header-upload-item-button]` | hidden (native tab) |
| Language | `[data-testid=language-selector-button]` | hidden |
| Search bar | `[data-testid=search-text]` (×2, one hidden desktop copy) | |
| Search input | `[data-testid=search-text--input]`, `input#search_text` | use `:visible`/first visible |
| Search type ("Catalogue" ▾) | `[data-testid=search-bar-search-type]` | items / members / help |
| Clear search | `[data-testid=search-text--clear-button]` | |
| Category tabs | `nav[data-testid=nav-tabs]`, items `[data-testid^=first-category-]` | |
| App banner | `[data-testid=app-banner-wrapper]`, `…-close-button`, `…-open-button` | hidden |
| Shipping note | `[data-testid=dismissible-sticky-banner]` > `[data-testid=shipping-fees-applied-banner]` | sticky, dismissible; kept |
| Footer | `footer[data-testid=main-footer]` | hidden |
| Main | `main` (`.u-background-white`), content `#content` | |

## Home feed (`/`)

| Element | Selector |
|---|---|
| Blocks container | `[data-testid=homepage-blocks]`, `[data-testid=homepage-block]` |
| Grid cell | `[data-testid=grid-item]` |
| Item card | `[data-testid=feed-item]` |
| Image / img | `[data-testid=feed-item--image]`, `…--image--img` |
| Link overlay | `a[data-testid=feed-item--overlay-link]` (href `/items/<id>-<slug>?homepage_session_id=…`) |
| Favourite | `button[data-testid=feed-item--favourite]`, count `[data-testid=favourite-count-text]` |
| Title / subtitle | `[data-testid=feed-item--description-title]`, `…-subtitle` (size · condition) |
| Price | `[data-testid=feed-item--price-text]`, incl. fee `[data-testid=total-combined-price]` |
| Load more | `button[data-testid=feed-load-more-button]` |

The grid is already two columns at phone width.

## Catalog / search / category (`/catalog`, `/catalog?search_text=…`, `/catalog/<id>-<slug>`)

| Element | Selector |
|---|---|
| Item card (search results) | `[data-testid^=product-item-id-]` with the same suffixes as `feed-item` (`--image`, `--overlay-link`, `--favourite`, `--price-text`, `--description-title`, `--bump-text`) |
| Grid cell | `[data-testid=grid-item]` |
| Filter button | `button[data-testid=trigger]` (text "Filter") → full-screen filter sheet (already app-like) |
| Ranking info | `[data-testid=search_results_ranking_link--pressable-button]` |
| Promoted closets | `[data-testid^=closet-promotion-]`, items `[data-testid^=closet-item-]`, CTA `[data-testid=closet-cta]` |
| Pagination | `nav[data-testid=catalog-pagination]`, `…--prev-page`, `…--page-N`, `…--next-page` |
| Sidebar (desktop filters) | `aside#sidebar` |
| Ad slots | `[data-testid=slot-container]` > … > `[data-testid=main-slot]#slot-leaderboard-int` / `#adplacement-N-int`; in-grid ones sit inside a `grid-item` |

## Item page (`/items/<id>-<slug>`)

| Element | Selector |
|---|---|
| Photos | `[data-testid=item-photo-N]`, `[data-testid=item-photo-N--img]` (grid collage, not a carousel) |
| Favourite | `button[data-testid=favourite-button]` |
| Breadcrumbs | `ul:has(> li > a[data-testid=breadcrumb])` (hidden) |
| Report | `a[data-testid=item-report-button]` (hidden; the item bar's menu clicks it) |
| Summary | `[data-testid=item-page-summary-plugin]` |
| Price | `[data-testid=item-price]`, `[data-testid=item-sidebar-price-container]` |
| Attributes | `[data-testid=item-attributes-<brand_menu_button,size_familiar,status,color,upload_date>]` |
| Shipping | `[data-testid=item-shipping-banner]`, price `[data-testid=item-shipping-banner-price]` |
| Message seller | `button[data-testid=ask-seller-button]` (hidden; a copy in the seller card clicks it) |
| Buyer protection | `[data-testid=buyer-protection-information-block]` |
| Seller | `[data-testid=profile-username]`, `[data-testid=user-info-details]` |
| Legal notes | `[data-testid=item-transparency-law]` |
| More from member / similar | `[data-testid=item-page-other_user_items-plugin]`, `[data-testid=item-page-similar_items-plugin]` |
| Sticky action bar | `[data-testid=item-sticky-buttons]` > `[data-testid=item-buyer-offer-button]` (Make an offer), `[data-testid=item-buy-button]` (Buy) |

The sticky action bar already exists and sits at the bottom of the WebView, so it lands right
above the native nav.

Layout (mobile), as the `item-page` mod flattens it: `section.item-main` > photos, a breadcrumb
cell with the report button, then a DIV > `item-page-sidebar-content` > [main card (Cell >
`box--item-details` > `details-list--main-info` [summary, `details-list--pricing`, in-demand
`[data-testid=high_demand_signal_info]`, `details-list--details` table] + `details-list__info`
[description cell, `translation-control`, shipping banner, `details-list--actions`]), buyer
protection card, seller card (profile link, badge cell `.u-phones-only`, last seen, Follow)],
`item-transparency-law`. The wrappers get `display: contents` and the blocks `order`. Then
`.item-feed`: Member's items header (`item-page-other_user_items_header-plugin`), bundle card
`[data-testid=buy-bundle-banner]`, grid; Similar items header and grid.

## Filters (search results)

| Element | Selector |
|---|---|
| Filters button | `button[data-testid=trigger]` |
| Filter list | `[data-testid=modal]` (ReactModal), sections `.web_ui__Cell__navigating` with `.web_ui__Cell__title` (Sort by, Category, Size, Brand, Condition, Colour, Price, Material) |
| Close / clear / apply | `[data-testid=modal-navigation-prefix]`, "Clear all", `[data-testid=filter-selection-button]` |
| Save search | `[data-testid=catalog-search-save-button]` |

## Auth (`/member/register/select_type`, `/member/login`)

Signed out, `/items/new` and `/inbox` redirect to `/member/register/select_type?ref_url=<path>`.

| Element | Selector |
|---|---|
| Title | `h1#auth_modal_title` |
| Google | `a[data-testid=google-oauth-button]` (blocked in WebViews by Google; don't use) |
| E-mail sign-up | `[data-testid=auth-select-type--register-email]` |
| Switch to log-in | `[data-testid=auth-select-type--register-switch]` |

## Routes seen in the JS bundles

`/member/<id>` (profile), `/member/items/favourite_list`, `/member/notifications`,
`/member/general/search`, `/member/login`, `/member/signup`, `/inbox`, `/my_orders`,
`/settings/profile`, `/settings/account`, `/settings/payments`, `/settings/security`.

## To map (signed in, on a device)

- Own profile link: which header/user-menu element links to `/member/<own id>`
  (`MainActivity.JS_FIND_PROFILE` looks in `header` and `[data-testid*=user-menu]`).
- Inbox list, conversation view (input position with the keyboard open), unread counter element
  (for the Inbox tab badge).
- Sell form (`/items/new`): photo picker input, category/brand/size selects.
- Favourites, notifications, `/my_orders`, shipping-label download (is it a `blob:` URL?).
- Checkout up to the payment page: which payment hosts and 3-D Secure frames load.
