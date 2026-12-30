package us.nineworlds.serenity.ui.presentercontract

/**
 * SPEC-01 Phase 6 amendment — RETIRED (2026-12-30).
 *
 * This central conformance suite was the tracer bullet for Phases 2–5: it drove
 * the RED→GREEN adoption of [us.nineworlds.serenity.common.mvi.MviPresenter]
 * across all 13 ViewModels. Its driving purpose is complete and its fixture
 * weight (per-ViewModel stubbed constructions) duplicated what each feature's
 * own contract test already provides.
 *
 * Enforcement now lives where the change happens: every ViewModel's contract
 * test declares its subject as `MviPresenter<Intent, State, Effect>`, so
 * removing the supertype from any ViewModel no longer merely fails a test —
 * it fails compilation of that ViewModel's own test file. Deterministic,
 * local, zero-maintenance.
 *
 * This file is kept only as a tombstone until the spec is closed out.
 */
