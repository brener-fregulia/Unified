/*
 * Unified native bridge spike (MDA0): the C ABI contract, version 1.
 *
 * Development-only. Never part of a production module, JAR or dist/.
 * Both implementations (rust/ and c/) export exactly these symbols; the Java
 * caller (java/) binds them through the Foreign Function & Memory API.
 *
 * Rules (docs/discovery/multiloader-rust-first.md, native bridge contract):
 *  - C ABI only; fixed-width integer types; no struct passed by value.
 *  - Every operation returns a status code; results go to caller-owned
 *    out-pointers or caller-owned buffers. The library never returns memory
 *    the caller must free, except the opaque context, which has exactly one
 *    destroy function.
 *  - The context is not thread-safe: one owner thread at a time.
 *  - No callbacks into the JVM, no threads started by the library.
 *  - A Rust panic never crosses the boundary: it becomes UNIFIED_SPIKE_ERR_PANIC.
 */
#ifndef UNIFIED_SPIKE_H
#define UNIFIED_SPIKE_H

#include <stddef.h>
#include <stdint.h>

#define UNIFIED_SPIKE_ABI_VERSION 1u

/* Status codes. Stable within an ABI version; new codes only in a new version. */
#define UNIFIED_SPIKE_OK                   0
#define UNIFIED_SPIKE_ERR_NULL_ARGUMENT    1
#define UNIFIED_SPIKE_ERR_INVALID_ARGUMENT 2
#define UNIFIED_SPIKE_ERR_OVERFLOW         3
#define UNIFIED_SPIKE_ERR_BUFFER_TOO_SMALL 4
#define UNIFIED_SPIKE_ERR_ABI_MISMATCH     5
#define UNIFIED_SPIKE_ERR_PANIC          100

typedef struct unified_spike_context unified_spike_context;

/* The ABI version this library implements. Callable before anything else. */
uint32_t unified_spike_abi_version(void);

/*
 * Creates a context. `abi_version` is the version the caller was written for;
 * a different value fails with ERR_ABI_MISMATCH and writes NULL to *out.
 */
int32_t unified_spike_context_create(uint32_t abi_version, unified_spike_context **out);

/* Destroys a context. NULL is accepted and ignored. Never call twice. */
void unified_spike_context_destroy(unified_spike_context *ctx);

/* Number of successful operations on this context (state owned by the library). */
int32_t unified_spike_context_operations(const unified_spike_context *ctx, uint64_t *out);

/* Small operation: a + b, or ERR_OVERFLOW if it does not fit in int32_t. */
int32_t unified_spike_add_checked(unified_spike_context *ctx, int32_t a, int32_t b, int32_t *out);

/* Batched operation 1: FNV-1a 64-bit hash of `len` bytes. `data` may be NULL only when len == 0. */
int32_t unified_spike_fnv1a64(unified_spike_context *ctx, const uint8_t *data, uint64_t len, uint64_t *out);

/*
 * Batched operation 2: per-pixel luma of packed 0xAARRGGBB pixels,
 * (54 R + 183 G + 19 B) >> 8, written to a caller-owned buffer of `out_len` bytes.
 * ERR_BUFFER_TOO_SMALL if out_len < count.
 */
int32_t unified_spike_luma(unified_spike_context *ctx, const uint32_t *argb, uint64_t count,
                           uint8_t *out, uint64_t out_len);

/* Test hook: panics inside the library (Rust) and reports ERR_PANIC. Never used outside tests. */
int32_t unified_spike_debug_panic(unified_spike_context *ctx);

/*
 * Copies the calling thread's last error message (UTF-8, NUL-terminated,
 * truncated to `capacity`) into `buffer` and returns its full length in bytes
 * without the terminator; 0 if there is none. `buffer` may be NULL when capacity == 0.
 */
uint64_t unified_spike_last_error(char *buffer, uint64_t capacity);

#endif
