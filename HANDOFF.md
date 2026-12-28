# Handoff

Project **state** as of **2026-12-28**. Rules, build commands and architecture are in [CLAUDE.md](CLAUDE.md); this file
says what exists, how each patch hooks in, what was tested, and what is open. Update it at the end of every session
(`morphe-handoff` skill).

**Contents:** [Start here](#start-here) · [Owner decisions](#owner-decisions-dont-reopen) ·
[Where things are](#where-things-are) · [What still needs a phone test](#what-still-needs-a-phone-test) ·
[Patches: Sync.ME](#syncme-47121--patchessyncme) · [Waze](#waze-52701--patcheswaze) · [CP](#cp-230--patchescp) ·
[pixiv](#pixiv-62070--patchespixiv) · [Updating an app](#when-an-app-updates) · [Releases](#releases) ·
[Open issues](#open-issues) · [Ideas](#ideas-not-started) · [Session log](#session-log)

## Start here

- **Newest build:** pre-release **v1.7.2-dev.3** (2026-12-28), three changes on top of stable **v1.7.1**: Discovery hides
  muted artists and tags (dev.1), the Popular tab respects the type, size and shape filters (dev.2), and the history only
  records works you opened or swiped to (dev.3). Waiting for the owner's phone test.
- **Nothing is half-built.** `dev` holds only those changes on top of `main`.
- **Next step:** hear back on v1.7.2-dev.3. A full release only when the owner asks for it.
- **Offered, not answered:** fixing the two mute problems found on 2026-12-28 (see [Session log](#session-log)).

## Owner decisions (don't reopen)

- **Every change ships as a pre-release** (`vX.Y.Z-dev.N`): push the `feat`/`fix` to `dev`, Actions publishes it, the owner
  installs it through Morphe Manager. No need to ask first; don't send `.mpp` files. A **full release** only when they ask.
- Repo stays **public** (Morphe Manager needs it), with the "MADE BY AI, NOT BY ME" / personal-use warning on top of the README.
- One repo for every patch they make; new apps get a new folder.
- pixiv **6.203.0** is dropped (2026-12-25), and so is the Waze 5.27.4.900 beta (2026-11-17). Don't check them any more.
- Piracola's pixiv patches live in this repo now. The priority there is the AI flagger and blocker.
- Waze "Trip history" doesn't merge waze.com drives; it opens Waze's own page instead.
- CP dark mode stays a colour inversion with a Light/Dark/Auto option in Manager (see the CP section for why).

## Where things are

| What | Where |
|---|---|
| Repo | https://github.com/SledgeSune/morphe-patches (`dev` = work, `main` = releases) |
| Local checkout | `C:\Programs\Claude\Morphe-Patches\morphe-patches`. Next to it: `morphe-patches-template` (reference clone), `Pixiv-Patched` (Piracola's repo, reference clone; v1.9.4 was copied) and the APKs |
| Add to Morphe | `https://morphe.software/add-source?github=SledgeSune/morphe-patches` |
| APKs in the parent folder | pixiv **6.207.0** (single `.apk`), Waze **5.27.0.1** build 1030748 (`.apkm`; the dropped beta is there too), CP **2.3.0** (single "antisplit" `.apk`). Sync.ME **4.71.2.1** is kept elsewhere: ask the owner |
| Tools on this PC | JDK 21 (Temurin), Android SDK with `dexdump`, jadx 1.5.6 (GUI jar only: `java -cp <jar> jadx.cli.JadxCLI`), Python 3.14, `gh` signed in as SledgeSune. No `unzip`: use Python's `zipfile` |
| Unit tests | `extensions/extension/src/test` (Waze trips), `extensions/pixiv/src/test` (AI rules, home filter and bookmarks page, double tap, downloader, home tabs, list sorting, mutes, native thumbnails, page cache). 39 tests, all pass on 2026-12-28 |

Decompiled sources aren't kept; recreate them with the `new-morphe-patch` skill.

## What still needs a phone test

There is no device here, so only the owner's reports count. "Applies" means `tryPatches` put it into the real APK.

| App | Confirmed by the owner | Not confirmed |
|---|---|---|
| **Sync.ME** | Hide ads | Hide upgrade prompts, Skip app promotions, Keep navigation bar, Disable tracking |
| **Waze** | Trip history: recording, Recent rows, side-menu page. Owner reported the stop button sitting under the top bar, so the button itself does appear | The new stop-button position and "ends at arrival" fix (v1.7.1), the "Drives on waze.com ›" page, Disable reroute auto-accept, Keep Waze alive, Remove ads |
| **CP** | Opens without going to the Store; dark mode applies | The theme-listener fix in v1.7.1 |
| **pixiv** | Discovery tab, double-tap to bookmark, Sort and search lists, bookmark count, AI bookmarks page (scan and removing) | Type, size and shape filters on the Popular tab (v1.7.2-dev.2); mutes in Discovery (v1.7.2-dev.1); history without the neighbouring works (v1.7.2-dev.3); search filters kept apart and reopened novels moving up in history (v1.7.1) |

- v1.7.1's last fixes (its dev.2) went into a full release **before a phone test**, the owner's call.
- The pixiv patches copied from Piracola were installed with builds the owner called "looking good" and "all working", but
  none was reported on by name. Ask before building on a specific one.

## Patches

Paths: patch code in `patches/src/main/kotlin/app/sledgesune/patches/<app>/`; helper code in
`extensions/extension/…/extension/<app>/`, for pixiv in `extensions/pixiv/…/extension/pixiv/`. Obfuscated names are for the
tested version only; fingerprints don't depend on them.

### Sync.ME 4.71.2.1 — `patches/syncme/`

| Patch | Hook |
|---|---|
| **Hide ads** (`ads/`) | `PremiumAccess.isAdFree()` (`Lcvc;->j()Z`) → `return true`. Matched by reads of `BillingProduct.GIFT_NO_ADS` then `NO_ADS` + `EnumSet.of`. Every ad surface and the ads SDK bridge (`e.a.f()`) check it. |
| **Hide upgrade prompts** (`promotions/`) | Onboarding paywall (`"the trial screen"`) jumps to onboarding-complete; `PromotionalHeaderManager.getActivePromotion` → null; `AfterSmsPromoPolicy.shouldShowPromoOnClose` → false; `PromoNotificationWorker.execute` → `Result.success()`; extension filters `UPGRADE_PRO`, `REMOVE_ADS`, `FREE_GIFT`, `ENABLE_SMS_FRAUD` from `getFilteredPromoBanners`. |
| **Skip app promotions** (`promotions/`) | `AppPromotionManager$Companion.prepareIntentForAppBannerAd` → null; `FreeGiftChecker.isToShow` → false. Mostly covered by Hide ads already. |
| **Keep navigation bar** (`navbar/`) | `AggressiveManager` (`Lzr;->a(Activity)V`, string `"is_enable_aggressive_mode_for_premium"`) → `return-void`. |
| **Disable tracking** (`tracking/`) | `com.syncme.utils.analytics.Analytics` init/track/identify/userProperty/flush → no-op (init turns off Firebase + Facebook collection by reflection); `SingularAnalytics.initOrSchedule` and the Facebook initializer (`Lu86;->a(Application)`, fingerprint excludes `Lcom/facebook/`) → no-op. Crashlytics left on. |

### Waze 5.27.0.1 — `patches/waze/`

| Patch | Hook |
|---|---|
| **Disable reroute auto-accept** (`reroute/`) | In the AlerterInfo converter (`Lcom/b/b/a/u;->d(AlerterInfo)`), `getTimerType()` goes through the extension: for provider `"RerouteSuggestion"` it returns `UNRECOGNIZED` (no countdown) and raises config 758 (`CONFIG_VALUE_REROUTE_SUGGESTION_FALLBACK_TIMER_SECONDS`, the native fallback timer in `libwaze.so`) to 24 h. |
| **Keep Waze alive** (`keepalive/`) | Option `minutes` (default 60) is written into the extension stub `minutes()`. After every config sync (`ConfigManager.onConfigSyncedFromServer` / `onConfigSyncedToServer`, shared helper `waze/shared/ConfigSyncFingerprints.kt`) the extension sets configs 858/859 `CONFIG_VALUE_POWER_BACKGROUND_TIMEOUT[_NEAR_DESTINATION]_MS` through `ConfigManager.setConfigValueLong` (native store; only Java reference is the debug list `com.waze.config.cx`). |
| **Remove ads** (`ads/`) | `AdsNativeManagerBase.showAdvertisementTakeoverJNI([B)` → `return-void` (full-screen ad when stopped). After every config sync, `WazeConfig` sets GOOGLE_ADS_{FEATURE,IN_CAR,DISCOVERY_PINS}_ENABLED, SEARCH_ADS{,_IN_CAR}_FEATURE_ENABLED, ADS_INVENTORY_PREDICTION_ENABLED, AD_EVENTS_FEATURE_ENABLED = false, GOOGLE_ADS_{,IN_CAR_}MAX_CONCURRENT_PINS = 0, ZSPEED_MIN_TAKEOVER_REQUEST_INTERVAL_SEC = 1e9, APP_LAUNCH_DYNAMIC_SPLASH_SCREEN_SHOW_FREQUENCY = "OFF". `WazeConfig` only writes when the value differs (a write may trigger another sync). |

#### Trip history (`history/`, `TripHistoryPatch.java`)

- **Recording:** starts at `onNavigationStateChangedJNI(true)`, ends at `NativeManagerBase.onReachedDestinationJNI` or when
  navigation stops. If the app was killed, the end is the last heartbeat, shown with `~`. Drives under 2 km (or under 3 min
  when the distance is unknown) are dropped: they are route previews and traffic checks.
- **Distance:** GPS fixes summed by the extension's own `LocationManager` listener; fallback is the drop in remaining
  metres from `onEtaDistanceChangedJNI`.
- **Destination:** `onRoutingDestinationChangedJNI` (GenericPlace proto, parsed by reflection).
- **Recent rows:** in the "Where to?" builder (`Lcom/waze/search/h/au;`, string
  `…SearchEmptyStateListBuilder.Item.GenericPlaceListItem`) each Recent cell goes through `decorateRecentCell`, which sets
  DestinationCell `trailingText` (duration) and `secondaryTrailingText` (km) by reflection. Field and class names come from
  their `toString()` strings, written into extension stubs at patch time. Match: venue id, then coordinates ±1500 µdeg,
  then title.
- **Side menu:** one more call to the menu-row Compose function after "Shut off" in `MainMenuActions`
  (`Lcom/waze/ui/n/ae;->c`, trace string `com.waze.ui.main_menu.MainMenuActions (`), icon `history_outline_24px`. The click
  is a `Proxy` of the app's Function0 and opens a full-screen Inbox-style page with the phone's drives and Copy CSV.
- **"Drives on waze.com ›"** opens the `CONFIG_VALUE_PRIVACY_DRIVE_HISTORY_URL` page in a WebView with the app's
  `X-Waze-Mobile-*` headers (`Lcom/waze/sharedui/web/g;->a(II)`), the way Waze's own page signs in
  (`com.waze.sharedui.web.c.loadUrl`, after `MyWazeNativeManager.isVerifiedUrl`). The older `Descartes/app/Archive/List`
  call needed a web login, which Google blocks inside WebViews, so it was removed.
- **Manual stop timer** (option `manualStop`, on by default): Waze decides you arrived too early. The reliable trigger is
  `onNavigationStateChangedJNI(false)`, because `onReachedDestinationJNI` can fire after it or never. The trip then stays
  open (`arrivedAt = now` if unset), GPS keeps running, and a "Timing … · tap to stop" chip ends it. The chip sits below
  the status bar and Waze's own top bar (`navbarInMainScreen`, whose height changes) and is re-placed on every layout; if
  Waze was in the background it appears on resume. A drive nobody stops (new navigation, app killed, 2 h since arrival)
  ends **at its arrival**, with the distance up to then.

Compared with Forsigh/waze-patches (GPLv3, 2026-11-11): theirs only fake the **Java** config getters, but most ad and
timeout keys are read only by `libwaze.so`, so ours write into the native config store. Their native-write helper skips
every write (`if-nez` after `getInstance()`).

### CP 2.3.0 — `patches/cp/`

A Flutter app: the UI is compiled Dart in `libapp.so`, so only the Java shell can be patched.

| Patch | Hook |
|---|---|
| **Allow sideloading** (`sideload/`) | The app is wrapped by **PairIP** (Google Play protection; `com.pairip.*`, real names kept). `Application.attachBaseContext` calls `LicenseClient.checkLicense(Context)`, which checks the install came from Play and, on a sideloaded/re-signed build, opens `LicenseActivity` → Play Store. Patch: `checkLicense` → `return-void`. Without it, no patched build opens. The simpler non-patch fix is Morphe Manager's **Install as Play Store** (installer = `com.android.vending`). |
| **Dark mode** (`darkmode/`) | The app has no dark theme, so the window is colour-inverted. `FlutterFragmentActivity.onCreate` (`Lq5/k;->onCreate`, strings `cached_engine_id` + `Could not instantiate FlutterFragment subclass (`) calls the background-mode getter (`Lq5/k;->i()I`, string `background_mode`) 3 times; the 3rd result becomes the render mode and is forced to 2 = texture (a SurfaceView can't be filtered). Index 0 of onCreate → `DarkModePatch.onActivityCreate` posts a hardware layer with a ColorMatrix (invert, hue +180°, black lifted to grey 18) on the decor view, and re-applies on config changes (MainActivity handles `uiMode` itself). Flutter's `decodeSystemUiOverlayStyle(JSONObject)` (`Ls2/F;->e`, strings `statusBarIconBrightness` + `systemNavigationBarIconBrightness`) → `adjustSystemBars` converts bar colours and swaps icon brightness. Follows the phone's dark theme; option "Always dark". |

**Why inversion:** the app has no dark theme (a single ThemeMode reference), so there is nothing to switch on. Inverting the
whole screen turns the dark CP green pastel and shadows into a light glow; no colour matrix fixes that (logo green about
`#2E8B3D` → `#AEC6AE`, and at most `#88A888` with full saturation). The menu is drawn by Flutter, so no switch can be
added inside the app. Current tuning: saturation 1.5, light ceiling 175, dark floor 40.

### pixiv 6.207.0 — `patches/pixiv/`

Includes Piracola/Pixiv-Patched v1.9.4 (GPL-3.0, credited in the README); **don't apply it together with that bundle**.
16 patches, all apply to 6.207.0 (checked 2026-12-28). Almost everything hangs on a few entry points:

| Entry point | Used by |
|---|---|
| `OkHttpClient.<init>(Builder)` (`shared/HttpClientHook.kt`) | Sort and search lists, search patches, mutes, AI flagger, downloader |
| `Pixiv.onCreate` index 0 | AI flagger, double tap, list sorting (activity callbacks) |
| `NavigationView.setNavigationItemSelectedListener` | Discovery row and Pixiv-Patched row in the drawer |
| `DetailBottomBarView.setWork` | AI flagger, history, downloader |

**Read pixiv's models only through `toString()`** (`WorkInfo.kt`): it keeps the real field names, while R8 renames the
fields every release (`illustAiType` was `w` in 6.203 and `x` in 6.207, which had silently broken the AI label).

#### Discovery feed (`discovery/`, `DiscoveryFeedPatch.java`, `HomeTabs`, `DiscoveryFragment`, `NativeWork`)

pixiv filters R-18 out of the app's home feed on the server (`POST /v1/home/all`, `/v1/illust/recommended`) and offers no
parameter for it, so this adds its own tab that reads the website's feed.

- **Tab:** second of five home tabs. The pager adapter (the class creating `StreetFragment` in `onBindViewHolder`) gets
  `getItemCount` = 5, `containsItem` < 5 and `DiscoveryFragment` in its else branch. Because the tab is second, every tab
  number between the pager and pixiv is translated (`HomeTabs`: shown 0-4, pixiv 0-3): page choice `pixivTab`, names
  `tabName`, saving `onTab`, start `startTab`, analytics screen name `screenTab`. **When pixiv updates, list every reader of
  the home pager's `getCurrentItem`:** 6.207.0 throws "Unknown home tab" on any other number. The tab survives switching
  bottom-bar screens, not an app restart. The drawer row under Home runs pixiv's Home row, then clicks the tab.
- **`DiscoveryFragment`** may only use Fragment members R8 kept: `<init>`, `onCreateView`, `onDestroyView`.
- **Feed:** `www.pixiv.net/ajax/discovery/artworks?mode=all|r18|safe&limit=60`, which needs the website's `PHPSESSID`
  cookie (401 without). Sign-in is a WebView on accounts.pixiv.net, or pasting a PHPSESSID; signing out expires it.
- **Buttons:** Discovery / New × All / Safe / R-18. "New" leaves out artists you follow, read from
  `/ajax/user/<self>/following` (public and private; own id = the digits before `_` in PHPSESSID), kept 1 h or until a
  pull-to-refresh. A batch that adds fewer than 12 works loads another.
- **What is left out:** works the website marks as masked, followed artists (New), AI works when the flagger is set to
  hide, and **muted artists or tags** (`LocalMutes.hides`). Mutes are checked on load and whenever a list is shown again;
  the account's own server mutes count only once pixiv has loaded them (opening its mute settings does that). Needs the
  Premium Features patch, which owns the mute list.
- **Pictures** are pixiv's own `ThumbnailView`: website JSON → app-API JSON → `PixivIllustApiModel` filled by field name
  (`Unsafe.allocateInstance`) → pixiv's converter (class name injected by the patch). Any failure falls back to a plain
  cell. Long press opens pixiv's menu through `IllustItemViewHolder.bind$lambda$1`, with the full work from
  `v1/illust/detail` so Save has the originals.
- **Opening a work:** explicit `IllustDetailSingleActivity` with the long extra `ILLUST_ID`; an `/artworks/` link goes
  through the splash screen.
- **Bookmarking uses the app API** (`POST app-api.pixiv.net/v2/illust/bookmark/add`, `v1/illust/bookmark/delete`) with
  `AccountManager.peekAuthToken(account of type net.pixiv, "unlimited")` and the app's own headers. The website route
  answers HTTP 403. The token can be stale; the error then says to open a work first.
- **Behaviour:** swipe changes rating, tapping the shown button scrolls up, pull down refreshes, each list keeps its place
  while the process lives.

#### Double-tap to bookmark (`doubletap/`)

- Every `jp.pxv.*` activity gets its `Window.Callback` wrapped in a Proxy on start.
- **Work page and lists:** the first DOWN on a picture is held; a second one within the double-tap time presses the
  picture's heart (`floating_like_button`, or the one `LikeButton` in the same card, never crossing a scroll container),
  otherwise the events are replayed unchanged. Touches on a gliding list, hearts, avatars and icons (< 56 dp) pass through.
- **Home feed** (Compose, no view per picture): `d94.a` (matched by strings) records the work and
  `Fragment.startActivity(Intent)` waits for the double-tap time; a second tap likes it through a throwaway
  `LikeButton.setWork(work)` + `performClick()`. **Discovery:** same wait, then its own bookmark call.
- Never unlikes: the liked state is `isBookmarked=` in the work's `toString()`.
- Not covered: full-screen viewer (double tap zooms there), novels on the home feed, pictures with no heart in their card.

#### Sort and search lists (`listsort/`, `ListSort.kt`, `ListSortScreens.kt`)

- pixiv's API can't sort or search these lists, so an interceptor reads the whole list, arranges it and answers the app
  30 works at a time with made-up `next_url`s (`sledgesune_list` / `sledgesune_from`, answered without network).
- Requests: `/v1/user/illusts`, `/v1/user/novels`, `/v1/user/bookmarks/illust|novel` (profiles) and
  `/v1/search/bookmark/illust|novel` (your own bookmarks page: no `user_id`, has `total`).
- pixiv's client has a 60 s limit per call; `RealCall.timeoutEarlyExit` (reflection) plus 20 s per page replaces it.
- Only IOExceptions may leave the interceptor (anything else crashes the app). A list cut short is shown, never cached.
- Applying a choice reopens the same screen with its `WORK_TYPE`; your own bookmarks page is refreshed through its
  pull-to-refresh listener instead, because reopening forgot Public/Private and its filters. Choices last until the last
  such screen closes.
- **Bookmark count:** the app drops `total_illust_bookmarks_public`, so `showBookmarkCount` asks `v1/user/detail` once per
  profile and writes "N works" over "All". pixiv gives no such total for novels or private bookmarks.

#### AI Work Flagger (`aiflag/`), largely rewritten

- Hooks `ThumbnailView.d`, `DetailBottomBarView.setWork` and `DetailImageViewHolder.bind` (work and page index taken from its
  own first two field reads).
- `AiRules.kt` decides from pixiv's label, tags, the artist list and trusted artists. Only pixiv's own label adds an artist
  to the list. Changes redraw what is on screen (`AiUiHelper.refresh`).
- The home feed is Compose, so works there can only be hidden, not labelled: `AiHomeFilter.kt` filters the `/v1/home/all`
  answer in "hide" mode. Discovery uses the same rules.
- **AI works in your bookmarks** (`AiBookmarksPage.kt`, opened from the AI settings) reads public then private bookmarks and
  removes the ticked ones; only pixiv's own label is ticked by default. 0.4 s between requests, 30 s wait on a rate limit.
  Novels aren't covered.

#### Search: how it works now

Read against 6.207.0 on 2026-12-28; not watched running.

- **Search Ranking** (`searchranking/`): pixiv ignores the popularity order for free accounts, so
  `/v1/search/illust|novel?sort=popular_desc` is answered from the free `/v1/search/popular-preview/…` list instead: about 30
  works, no more pages. That endpoint only takes the word, match target, AI type and dates, so the phone applies the type,
  size and shape filters itself (`SearchRankingHelper.matches`), which can leave few or none of the 30. **Tool, novel length
  and other filters still do nothing on the Popular tab.**
- **Bookmark Threshold** (`searchthreshold/`, `BookmarkThreshold.kt`): drops works under a chosen count, or keeps the top X %.
  Off until a number is set. When over half a page is gone it borrows following pages (up to 4 at once, 2 s by default,
  0–10 s), cached 5 min; a funnel button lists what was filtered (max 200). On the Popular tab it can only cut the 30.
- **Popular Search Unlock** (`popularsearch/`): listed as off, but Search Ranking depends on it and always pulls it in. It
  makes the search screen treat the account as premium, so the app asks for the popular order at all.
- **Popular Search Trial**: keeps the trial countdown at 7 days. Does nothing while Unlock is applied.

#### Premium Features and mutes (`premium/`, `mute/`)

- Forces the in-app premium flags (`OAuthUser`, `ProfileApiModel`, `PixivProfile` constructor). This opens what the app
  locks by itself; anything pixiv's servers check stays locked. The `PixivProfile` hook still matches (22 parameters) but
  nothing reads that field, so it has no visible effect.
- Mutes are saved per account on the phone, without pixiv's limit, and never sent to pixiv. The account's own server mutes
  are merged into the list; removing one of those does go to pixiv.

#### Other copied patches

| Patch | What it does and where |
|---|---|
| **Adblocker** (`adblock/`) | Both "may show ads" gates answer false; the banner frame is collapsed when built (its size comes from its own container); interstitials and rate dialogs blocked |
| **Browsing History** (`history/`) | Records works at `DetailBottomBarView.setWork`, once their page is the one the `ViewPager` rests on (it builds the neighbours early), and novels at `JavaScriptNovel.<init>` between the reader's `onCreate` and `onDestroy`; replaces pixiv's premium-only `BrowsingHistoryActivity` |
| **Downloader** (`downloader/`) | Save button on the work page, into `Pictures/Pixiv`; animated works as a zip in `Download/Pixiv` |
| **Enhanced Viewer** (`viewer/`) | Shows the standard picture until the full one loads. Our change: page addresses come from `toString()` (the `u` field moved in 6.207) |
| **Novel Text Copy** (`novelcopy/`) | Text selection in the reader, captions and series pages; copy title/author, save the text to Downloads |
| **OLED Dark Theme** (`theme/`) | Dark colours in `colors.xml` become black. Fails silently if the file changes |
| **Pixiv-Patched Drawer Entry** (`ui/`) | Drawer row for the settings page (`PatchedSettings.kt`): AI, search ranking, threshold, patch states, history. `PageHost.keepClearOfBars` keeps every page off the system bars |

#### What pixiv stores on the phone (SharedPreferences)

| File | Holds |
|---|---|
| `sledgesune_discovery` | The last Discovery button used (the website sign-in is a cookie, not here) |
| `pixiv_ai_filter_prefs` | AI rules, flagged and trusted artists |
| `pixiv_patched_mutes` | Mutes per account |
| `pixiv_patched_history` | Browsing history |
| `pixiv_search_ranking_prefs` | Search ranking and bookmark threshold |

Waze keeps drives in `sledgesune_trips_v2` (JSON; the older `sledgesune_trip_history` is cleared). None of this is backed
up by the patches: uninstalling the app or clearing its data loses it.

## When an app updates

Use the `update-app-version` skill. For pixiv also check, because these don't fail loudly:

1. Readers of the home pager's `getCurrentItem` (Discovery tab numbers).
2. `toString()` of the work model still has the names `WorkInfo.kt` reads.
3. The hooks that skip quietly when nothing matches: `PixivProfile` constructor, history activities, OLED colours, caption
   selection.
4. `d94.a` and the Compose home feed (double tap).

A new Piracola release: compare with the `Pixiv-Patched` clone by feature; the AI flagger, viewer and shared hooks differ
from theirs on purpose.

## Releases

Pushing to `dev` or `main` runs `release.yml`: unit tests first, then semantic-release. Rules are in CLAUDE.md › Git and
releases.

- **Pre-release:** push a `feat`/`fix` to `dev`. Check with `gh run list --workflow Release -L 3`, then that
  `patches-bundle.json` on `dev` points to the new version, then `git pull --ff-only` (the bot commits).
- **Full release:** `git push origin origin/dev:refs/heads/main`. If the tip is the bot's `[skip ci]` commit, nothing starts:
  run `gh workflow run release.yml --ref main` (worked for v1.7.1).
- **Don't release by hand.** On 2026-12-05 a hand-made v1.5.0-dev.4 raced the Action, which didn't know hand-made tags, went
  back to dev.1 and sent the owner's Manager an old bundle. If a hand release is ever unavoidable, semantic-release needs a
  note **on the tag's commit** (our tags are annotated, and a note on the tag object is invisible to it), then push it:
  `git notes --ref semantic-release-<tag> add -f -m '{"channels":["dev"]}' <tag>^{commit}`.

| Stable | Date | What came with it |
|---|---|---|
| v1.7.1 | 2026-12-25 | Fixes from the review and the whole-repo audit (all four apps' code) |
| v1.7.0 | 2026-12-25 | pixiv: Discovery as a home tab, sort and search in lists, bookmark count |
| v1.6.0 | 2026-12-25 | pixiv: Piracola's patches, new AI flagger, AI bookmarks page, double tap everywhere, 6.207.0 |
| v1.5.0 | 2026-12-06 | pixiv: Discovery feed, double tap. Waze: manual stop timer |
| v1.4.0 | 2026-11-16 | CP: Dark mode, Allow sideloading |
| v1.3.0 | 2026-11-11 | Waze: Keep Waze alive, Remove ads |
| v1.2.0 | 2026-11-11 | Waze: Trip history reworked |
| v1.1.0 | 2026-11-10 | Waze: reroute, Trip history |
| v1.0.0 | 2026-11-08 | Sync.ME patches |

## Open issues

1. The rows under [What still needs a phone test](#what-still-needs-a-phone-test). Ask the owner before building on them.
2. pixiv's Popular tab ignores the tool, novel length and other remaining search filters (above).
3. Possible blockers nobody has seen yet: Waze's server may lock config 758 (reroute) or 858/859 (keep alive).
4. Issues are still enabled on the GitHub repo although the owner offers no support.
5. Known limits marked `shortcut:` in the code: the AI settings list shows 200 artists; lists are cut off at 6000 works when
   sorting (`ListSort.kt`).

## Ideas not started

- pixiv: back up and restore the settings and lists above.
- pixiv: hide works you've already seen in Discovery.
- Waze: record drives without a destination (needs a driving or location signal).
- Waze: export trip history to a file instead of the clipboard.
- Waze: show waze.com drives in Recent rows (that list has no destination, so they can't be matched now). Lead:
  `libwaze.so` contains `https://www.waze.com/_user/trips/`.

## Session log

Newest first. Details of each change are in the sections above and in `CHANGELOG.md`.

- **2026-12-28** — Popular tab respects the type, size and shape filters. Review of the pixiv patches found, by reading the
  code: history also recorded the works next to the one you opened, because pixiv's pager builds their pages early (`a94.R`
  calls `setWork` from `onCreateView`), fixed in dev.3. Not fixed: opening the mute settings offline makes Discovery forget the
  account's own mutes until they load again; Discovery can stay on "Loading…" if you mute everything in an exhausted list.
- **2026-12-28** — Discovery respects mutes (v1.7.2-dev.1). Read through search and premium against 6.207.0: all hooks
  still fit. This file rewritten by app, with old notes checked and corrected.
- **2026-12-25** — Whole-repo audit, "fix all": Waze stop button and forgotten drives, pixiv search memory and novel history,
  CP theme listener, tests before every release, hand-release skill removed. Released as v1.7.1.
- **2026-12-25** — Review of v1.6.0..v1.7.0, "fix all": list sorting survives bad connections and keeps private bookmarks.
- **2026-12-25** — Sort and search lists, bookmark count; 6.203.0 dropped. Owner: "working". Released as v1.7.0.
- **2026-12-25** — Discovery moved from a separate page into pixiv's second home tab; its six buttons condensed to two rows.
  Owner: "all working".
- **2026-12-25** — Double tap everywhere, AI bookmarks page, pages kept clear of the system bars. Owner confirmed all three.
- **2026-12-25** — Copied Pixiv-Patched v1.9.4, rewrote the AI flagger, added 6.207.0 and `gradlew tryPatches`.
- **2026-12-05/06** — pixiv added: Discovery feed and double tap, ten test builds with the owner. Actions works again.
  Released as v1.5.0.
- **2026-11-17** — Waze manual stop timer. The first version showed no button because it waited for
  `onReachedDestinationJNI`; now it uses `onNavigationStateChanged(false)`. Beta support dropped.
- **2026-11-16** — CP added; dark mode tuned over three builds. Waze checked against stable 5.27.0.1. Released as v1.4.0.
- **2026-11-11** — Trip history v1 showed a 0-minute "drive" (a route preview): reworked. Reviewed Forsigh/waze-patches;
  added Keep Waze alive and Remove ads. Released as v1.2.0 and v1.3.0.
- **2026-11-10** — Waze added; skills and this handoff written. Released as v1.1.0.
- **2026-11-08** — Tools installed, Sync.ME patches, repo made public. Released as v1.0.0.
