# Common Deepening Patterns

## Pattern A: Merge UseCase into Repository

**When:** UseCase just delegates to one repo method with no composition/rules.

**Action:** Absorb UseCase into Repository. Add caching, error-mapping, or retry logic that justifies the Repository's existence as a deep module.

**Before:** `GetPaymentsUseCase.invoke()` → `PaymentsRepository.getPayments()` → `PaymentsDataSource.fetch()`
**After:** `PaymentsRepository.getPayments()` (with internal caching + error mapping) → `PaymentsDataSource.fetch()`

**Checklist:**
- UseCase has single `invoke()` method
- No composition of 2+ repositories
- No business rules beyond delegation
- Repository gains caching/mapping/retry responsibility

---

## Pattern B: Collapse Mapper Explosion

**When:** Dozens of tiny mapper files exist for single DTO field transformations.

**Action:** Replace N mapper files with `toDomain()`/`toUiModel()` methods on the domain model itself (companion `from*` factories + instance `to*` methods).

**Before:** `PaymentDtoMapper.kt`, `PaymentUiMapper.kt`, `PaymentEntityMapper.kt` (3 separate files)
**After:** `Payment.kt` with `companion object { fun fromDto(dto): Payment }` + `fun toUiModel(): PaymentUiModel`

**Checklist:**
- Mapper has no logic beyond field assignment
- No shared mapper reused by 3+ unrelated models
- Model class is the natural owner of the transformation

---

## Pattern C: Deepen ViewModel with Sealed UI State

**When:** ViewModel exposes 5+ separate LiveData/StateFlow fields that Fragment/Composable combines manually.

**Action:** Replace with a single `sealed interface UiState` — moves UI logic into ViewModel, simplifies Fragment/Composable to a single `collect` + `when` block.

**Before:**
- `val isLoading: StateFlow<Boolean>`
- `val payments: StateFlow<List<Payment>>`
- `val error: StateFlow<String?>`
- `val isEmpty: StateFlow<Boolean>`
- `val retryVisible: StateFlow<Boolean>`

**After:**
- `val uiState: StateFlow<PaymentsUiState>` where `PaymentsUiState` is `Loading | Success(payments) | Error(message, retryable) | Empty`

**Checklist:**
- 3+ related StateFlow/LiveData fields exist
- Fragment/Composable has complex conditional rendering logic
- States are mutually exclusive (not independent)

---

## Pattern D: Extract God Activity/Fragment Delegates

**When:** Activity or Fragment exceeds 500 lines with 10+ `@Inject` fields spanning multiple concerns.

**Action:** Extract responsibility groups into delegate classes. Activity/Fragment becomes a thin coordinator that wires delegates to lifecycle.

**Delegate categories:**
- Navigation delegate (handles all navigation events)
- Analytics delegate (handles all tracking)
- Permission delegate (handles runtime permissions)
- UI binding delegate (handles view setup)

**Checklist:**
- Class has 10+ injected dependencies
- Responsibilities span 3+ concerns (navigation, analytics, permissions, etc.)
- Methods can be grouped by concern with no cross-concern data sharing

---

## Pattern E: Consolidate Scattered Concern

**When:** Same concept (e.g., "payment status") is touched in 5+ files across the module with no single owner.

**Action:** Create a dedicated class that owns the concept end-to-end. Other files delegate to it.

**Checklist:**
- Concept appears in 5+ files
- Changes to the concept require editing multiple files
- No existing class is the clear "owner"
