# RP5 crash diagnostics expansion

This test branch extends the existing RP5 diagnostics without changing emulation,
Vulkan scheduling, cache policy, or memory-management behaviour.

## Added Android memory context

- The existing five-second Android sampler now records process PSS/RSS, Dalvik,
  native and other PSS, Java heap use/limit, native heap allocation, system
  available/total memory, Android's memory threshold, and the low-memory flag.
- A compact snapshot is copied into the bounded RP5 event history every 30
  seconds and whenever Android reports low memory or available memory falls
  below its threshold.
- `Application.onLowMemory()` and `onTrimMemory(level)` are recorded as
  lifecycle events.
- The previous-process exit report retains Android's authoritative exit reason,
  status, timestamp, description, PSS and RSS. It now also labels memory values
  sampled in the *new* process separately; those values must not be mistaken
  for the terminated process's memory usage.

## Vulkan device loss

The shared Vulkan `Check` and `Filter` wrappers now emit an explicit
`RP5 Vulkan device lost` error when they receive `VK_ERROR_DEVICE_LOST`,
before the existing Vulkan exception path runs. This catches device-lost
results routed through these wrappers, including scheduler and resource
operations.

The shared wrapper does not know the originating Vulkan function name. The
log explicitly says so rather than inventing a call site. Results returned
without passing through `Check` or `Filter` are not covered by this hook.
No `VK_EXT_device_fault` query is added in this iteration because extension
support and device-function lifetime need separate validation.

## Existing diagnostics reused

- The bounded `rp5-events.log` already preserves recent lifecycle and crash
  breadcrumbs across process restarts.
- Existing RP5 shader/pipeline counters already report worker and inline build
  counts, duration and maxima, scheduler stalls, and async skipped/exempted
  draws.
- The five-second Android sampler already records thermal context and writes
  to the regular Eden log.

## Deliberate limitations

This patch does not yet convert every guest panic or host assertion into a
separate structured event. Those remain available in the Eden log export.
It also does not claim that a device-lost result identifies the underlying
driver defect, or that memory snapshots identify the allocator responsible.

No runtime optimisation or automatic recovery is included. All changes are
diagnostic-only; on-device validation is still required.
