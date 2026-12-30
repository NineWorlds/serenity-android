# G2 Boundary — Pure-Core Rule (`:serenity-common`)

**Established:** SPEC-001 (ADR-20261228-03), Phase 6–9 execution, 2026-12-29.
**Status:** Enforced via build config + human/agent verification (see "Enforcement Note").

## The Rule

`:serenity-common` is the **pure-core ring** of the strangler-fig migration
(ADR-20261228-03, PRD §9 G2):

1. **Zero `androidx.*` imports** in `src/main/kotlin/us/nineworlds/serenity/common/**`
2. **Zero Toothpick annotations** in `domain/**` — DI belongs to the wiring layer
3. **No protocol-library imports** — `:emby-lib` / `:jellyfin-lib` types never appear
   here; seams (e.g. `ServerDiscovery`) isolate them behind domain-owned interfaces
4. **No Android framework types** — pure Kotlin/JVM only

## How the Boundary Is Drawn Today

| Ring | Contents | Allowed deps |
|------|----------|--------------|
| `common.mvi` | `MviViewState`, `MviIntent`, `MviEffect`, `MviPresenter`, `StateDelegate`, `StateDelegateImpl` | kotlinx-coroutines only |
| `common.domain.model` | `EmbyServer`, `ServerConnection`, `ClientType` | none |
| `common.domain.service` | `ServerDiscovery` (seam) | `domain.model`, `repository.Result` |
| `common.domain.repository` | `ServerRepository`, `PreferencesRepository` + in-memory impls, `Result` | `domain.model`, kotlinx-coroutines |

DataStore-backed preferences and the `EmbyServerDiscover`→`ServerDiscovery` adapter
live in `:serenity-app` (wiring layer), by design.

## Enforcement Note (Honest Accounting)

- **Build-level:** `serenity-common/build.gradle.kts` declares no androidx/datastore
  dependencies for main sources — an accidental `import androidx.*` that needs more
  than `androidx.annotation` fails to resolve at compile time.
- **The KernelStructureGuardTest retraction:** Phase 8 shipped a source-text-scanning
  JUnit guard; it was **deleted same-session** after review showed it was fragile
  (`System.getProperty("user.dir")` path coupling) and enforced what compile config +
  review already cover. Its retraction rationale is recorded in
  `spec001_manifest.md` Phase 8 log. Do not recreate it from the Phase 8 spec text.
- **Verification method used in SPEC-001:** `grep "^import androidx"` over
  `src/main/kotlin` (35 files, zero matches) at Phases 6/8, plus IDE inspection.
  Repeat this check when the ring grows, or replace with a Gradle-level check
  (detekt rule / custom lint) if the team wants build-time enforcement.

## Related

- `spec001_manifest.md` — Phase 6 (spec-defect correction: `EmbyServerDiscover`
  is not on `:serenity-common`'s classpath by design; domain seam introduced),
  Phase 9 (SerenityModule bindings; srcDir bridge for the unattributed `.java`
  files in `src/main/kotlin`).
- ADR-20261228-03 §Extraction Details 1; PRD §9 G1/G2.

---

## SPEC-003 Phase 1 Addendum — Browse & Search Data-Flow Map (2026-12-29)

**Verified from on-disk sources during SPEC-003 Phase 1 (Task 1.5).**

### Browse flow (MainMenu)

```
MainActivity.kt (118L)
  └─ MainMenuFragment.kt (141L, Moxy view: MainMenuView)
       ├─ moxyPresenter { MainMenuPresenter }  ← moxyPresenterProvider
       └─ view callbacks (loadMenu / loadCategories / updateCategories / clearCategories / showLoading / hideLoading)

MainMenuPresenter.kt (124L, @InjectViewState Moxy presenter, mainmenu package)
  ├─ retrieveMainMenu()
  │    └─ CategoryRepository.loadMainMenu(): Result<List<CategoryInfo>> → viewState.loadMenu
  └─ populateMovieCategories(itemId, type)
       └─ CategoryRepository.retrieveCategories(itemId): Result<List<CategoryInfo>>
            └─ for each filtered category (skips "unwatched"):
                 Pager(PagingConfig(pageSize=8, initialLoadSize=10, enablePlaceholders=false, prefetchDistance=4)) {
                     VideoCategoryPagingSource(repository, category, itemId, type)
                 }
                   .flow.map { it.map { VideoCategory(type, item) } }
                   .cachedIn(presenterScope)
                   .collectLatest { viewState.updateCategories(category, pagingData) }

MainMenuVideoContentVerticalGridFragment.kt (122L, RowsSupportFragment)
  ├─ adapterMap: ConcurrentHashMap<String, SerenityPagingDataAdapter<VideoCategory>>  ← keyed by categoryDetail
  ├─ updateCategory(categoryInfo, PagingData<VideoCategory>) → adapter.submitData(pagingData)
  └─ setupGallery(categories: CategoryVideoInfo) → one ListRow per category

SerenityPagingDataAdapter.kt (65L) + CategoryVideoPresenter — legacy leanback paging row rendering
```

### Repositories / data sources that must move behind a BrowseContract

| Legacy consumer | What it touches | Destination under MVI/Compose |
|---|---|---|
| `MainMenuPresenter` (Moxy) | `CategoryRepository.loadMainMenu()`, `CategoryRepository.retrieveCategories(itemId)` | `BrowseContract` (MVI intent → state) in `:serenity-common`-adjacent domain ring |
| `VideoCategoryPagingSource` | `CategoryRepository` page fetches per category | stays a PagingSource, but must be constructible from the BrowseViewModel (not the Moxy presenter) |
| `MainMenuFragment` | `MenuMediaContainer(event.mediaContainer).createMenuItems()` → `List<MenuItem>` | mapping stays in the app layer; the ViewModel exposes ready `List<MenuItem>` in state |
| `MovieSearchFragment` (Java, 201L) | `MovieSearchIntentService` via `Handler`+`Messenger` (legacy IPC-ish callback) | search query → repository call behind `SearchContract`; the Handler/Messenger bridge is purged, not rehosted |
| `MovieSearchFragment` | `SerenityClient.createImageURL(...)` for background fan-art | image-URL building stays a wiring-layer concern; screen receives URL strings in state |

### G2 boundary implications (binding for SPEC-003 Phases 2–3)

1. **`PagingData` never crosses G2.** `androidx.paging` is an androidx artifact;
   `:serenity-common` must not import it. The kernel contract carries snapshot
   lists; `PagingData<VideoCategory>` flows are built in the **app-layer**
   ViewModel from repository page-fetch functions (repo stays pure-core).
2. **`CategoryRepository` page-fetch methods are already G2-clean** (kotlinx
   coroutines + domain models only) — the strangler slice re-hosts the *pager
   construction*, not the repository.
3. **`MenuItem` / `CategoryInfo` / `VideoContentInfo` are core-model types,
   not androidx types** — they may appear in MVI state, but any View-specific
   types (Glide bitmaps, leanback presenters) stay out of the state contract.
4. **Search is synchronous-query, list-result** — no PagingData needed for
   Slice 1; `SearchContract` returns `List<VideoContentInfo>` snapshots.
5. **`MovieSearchIntentService` (Service + Messenger) is a legacy transport** —
   rehosting it into Compose would be a spec violation of "refactored exactly
   once"; it is purged with the screen, and the ViewModel calls the repository
   directly (suspend, coroutines).

### Open items deferred to Phase 2/3 RED tasks (not Phase 1 scope)

- Exact `BrowseContract` / `SearchContract` signatures — decided in RED,
  informed by this map.
- Whether `SerenityMainRepository` (vs `CategoryRepository`) is the correct
  seam for background-image URLs — verify during Slice RED when the consumer
  surface is defined.
- `androidx.paging:paging-compose` dependency gap (Task 1.4 evidence) —
  must be resolved before Phase 3 Task 3.2.
