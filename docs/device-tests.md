# Device test checklist

Run before every release, in light and dark mode, portrait and landscape. Use a debug build so
`chrome://inspect` and `adb logcat -s boltV` (blocked hosts) are available.

Cold start: `adb shell am start -W -n io.github.luminoowo.boltv/.MainActivity` (note TotalTime), with no
white flash before the feed shows.

| Area | Check | 1.1.0 |
|---|---|---|
| Start | Cold start time; no unstyled or white flash; dark mode applied on the first frame | ☐ |
| Consent | Fresh install: no cookie banner appears, the `OptanonAlertBoxClosed` cookie is set, and the site's "Cookie settings" link still opens the preference center | ☐ |
| Login | E-mail + password; DataDome challenge (if shown) can be solved | ☐ |
| Tabs | Home `/`, Search `/catalog`, Sell `/items/new`, Inbox `/inbox` signed in; Profile opens **your** profile from an item page | ☐ |
| Search | Query, filters sheet, category browsing, pagination / load more | ☐ |
| Item | Photos, favourite, Message seller, Make an offer, Buy; sticky bar above the nav | ☐ |
| Sell | Listing with camera **and** gallery (multi-select); category/brand/size pickers | ☐ |
| Chat | Conversation list, send a message, keyboard does not cover the input, privacy/cookie footer hidden below the composer | ☐ |
| Checkout | Up to the payment page; 3-D Secure / PayPal / Klarna redirects stay in the app | ☐ |
| Labels | Shipping label download (note whether it is a `blob:` URL, which isn't supported yet) | ☐ |
| Settings | Long-press Profile: switch market, toggle each option, clear data signs out | ☐ |
| OLED theme | Toggle OLED black in boltV Settings; verify Sell, Browse, item, checkout, Profile, bottom tabs, status/navigation bars, pink accents, and hidden Vinted wordmark; confirm no website-header theme control appears | ☐ |
| 3rd-party cookies | With them blocked: checkout payment page and 3-D Secure still work? | ☐ |
| External links | Option on: a tapped non-Vinted link opens a Custom Tab; payment redirects do not | ☐ |
| Deep links | A `https://www.vinted.fr/items/...` link from another app opens in boltV | ☐ |
| Offline | Airplane mode: themed offline page, "Try again" works | ☐ |
| Blocklist | `adb logcat -s boltV`: nothing essential blocked | ☐ |
