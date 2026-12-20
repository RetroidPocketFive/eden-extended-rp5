# RP5 / TOTK optimisation roadmap: memory-aware pipeline scheduling and async draw safety

**Status:** Planned permanent project work  
**Target:** Retroid Pocket 5 (Snapdragon 865 / Adreno 650), with Tears of the Kingdom as the primary validation workload  
**Baseline:** `rp5-development`  
**Origin of ideas:** Technical review of Peanuts Native. This document records adaptation goals, not a claim that Peanuts code has been copied.

## Objective

Make shader/pipeline compilation more resilient under the RP5's memory constraints while reducing visual correctness risks from asynchronous pipeline creation. These are intended to become maintained parts of the RP5 development line and a foundation for subsequent optimisation work, not one-off experiments.

## Workstream 1 — memory-aware pipeline-build scheduling

### Intended behaviour

- Bound concurrent graphics and compute pipeline builds according to available memory headroom and other safe device/runtime signals.
- Prioritise pipelines needed by the active frame over speculative pipeline-cache warm-up.
- Defer or throttle speculative warm-up when memory pressure is elevated; resume conservatively when pressure subsides.
- Keep scheduling decisions centralised and observable rather than scattering device-specific thresholds through pipeline code.
- Use conservative RP5-calibrated policy values. Do not copy Peanuts Native's Adreno 740 / kernel-specific thresholds directly to the Adreno 650.

### Engineering requirements

- Audit the existing pipeline worker pool, disk-cache loading path, and all enqueue/build call sites before changing concurrency.
- Avoid blocking the render thread on speculative work.
- Preserve correctness and eventual completion: deferred work must remain queued or be safely retried.
- Define safe fallback behaviour when memory telemetry is unavailable or unreliable.
- Avoid introducing per-frame polling or expensive memory queries. Sample at appropriate scheduling boundaries.
- Record active build count, queue depth, deferred warm-up count, and the reason for throttling when diagnostics are enabled.

## Workstream 2 — semantic safety for asynchronous draws

### Intended behaviour

Avoid skipping a draw solely because its graphics pipeline is still compiling when the draw may have immediate or non-recoverable side effects.

Investigate Eden's own shader and render-target metadata to identify relevant cases, including:
- small or transient render targets where a skipped draw may not be reproduced later;
- shader writes to storage buffers, images, or other memory-backed resources;
- other draw classes whose effects are not safely recoverable by replaying a later frame.

### Engineering requirements

- Trace the current async pipeline creation and draw-skip path end to end.
- Prefer semantic metadata already produced by Eden's shader analysis and pipeline state over primitive-size heuristics.
- If metadata is incomplete or ambiguous, retain a conservative existing fallback rather than guessing that a draw is safe to skip.
- Keep the safety decision separate from pipeline scheduling so each can be tested and reviewed independently.
- Add diagnostics for protected draws, skipped draws, and the reason for each decision when diagnostics are enabled.

This work may trade some apparent smoothness for visual correctness in affected cases. It is not to be presented as an FPS optimisation without measurements.

## Implementation sequence

1. **Audit and design:** map worker-pool ownership, queue priorities, cache warm-up, memory telemetry available on Android, and async draw-skip semantics.
2. **Scheduling foundation:** implement a bounded, priority-aware scheduling policy with conservative fallback behaviour.
3. **Draw-safety audit and implementation:** identify reliable semantic guards and implement only cases supported by Eden metadata.
4. **Diagnostics and tests:** add focused tests for queue ordering, throttling/resumption, fallback behaviour, and draw-protection decisions.
5. **RP5 validation:** build arm64 `assembleMainlineRelWithDebInfo`; test on the Retroid Pocket 5 with TOTK title ID `0100F2C0115B6000`, game version `1.4.3`. Compare identical routes/settings with diagnostics off and on where relevant.
6. **Promotion:** merge into `rp5-development` only after review, successful build, and documented on-device results. Keep default Git branch `main` unchanged unless separately requested.

## Acceptance criteria

- No unbounded growth in concurrent pipeline builds or speculative warm-up queue.
- Current-frame pipeline work is demonstrably prioritised over speculative warm-up.
- Memory-pressure throttling is observable and safely recovers.
- Draw-safety rules are based on Eden metadata, with conservative behaviour when uncertain.
- No shader-cache format or save-data changes are required.
- Arm64 build succeeds and the APK is installable on RP5.
- On-device validation records build commit, driver, game version, settings, route, shader-cache state, frame-time/stutter observations, and any visual regressions.
- No FPS, memory-use, or stability improvement is claimed without measurements.

## Scope boundaries

- RP5 / TOTK is the primary target and validation environment.
- Do not port Peanuts Native's GPU clock forcing, KGSL-specific interfaces, guest-memory mapping allocator, or native ARM64 rewriter as part of these workstreams.
- Treat Peanuts Native as a source of design ideas. Any future code reuse requires a separate file-level licence and provenance review.
- Keep each workstream in reviewable commits and a dedicated feature branch until validated.
