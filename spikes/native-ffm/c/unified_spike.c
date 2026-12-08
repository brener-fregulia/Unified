/*
 * Reference implementation of abi/unified_spike.h in C (development-only).
 *
 * Exists so the Java/FFM side, the ABI and the benchmark can be validated
 * without a Rust toolchain. The Rust crate in ../rust is the implementation
 * the spike is about; both must pass the same Java tests.
 * unified_spike_debug_panic cannot panic in C: it only reports ERR_PANIC.
 */
#include "unified_spike.h"

#include <stdlib.h>
#include <string.h>

#define EXPORT __attribute__((visibility("default")))

struct unified_spike_context {
    uint64_t operations;
};

static _Thread_local char last_error[256];

static int32_t fail(int32_t status, const char *message) {
    strncpy(last_error, message, sizeof last_error - 1);
    last_error[sizeof last_error - 1] = '\0';
    return status;
}

EXPORT uint32_t unified_spike_abi_version(void) { return UNIFIED_SPIKE_ABI_VERSION; }

EXPORT int32_t unified_spike_context_create(uint32_t abi_version, unified_spike_context **out) {
    if (out == NULL) return fail(UNIFIED_SPIKE_ERR_NULL_ARGUMENT, "out is null");
    *out = NULL;
    if (abi_version != UNIFIED_SPIKE_ABI_VERSION) return fail(UNIFIED_SPIKE_ERR_ABI_MISMATCH, "abi version mismatch");
    unified_spike_context *ctx = calloc(1, sizeof *ctx);
    if (ctx == NULL) return fail(UNIFIED_SPIKE_ERR_INVALID_ARGUMENT, "out of memory");
    *out = ctx;
    return UNIFIED_SPIKE_OK;
}

EXPORT void unified_spike_context_destroy(unified_spike_context *ctx) { free(ctx); }

EXPORT int32_t unified_spike_context_operations(const unified_spike_context *ctx, uint64_t *out) {
    if (ctx == NULL || out == NULL) return fail(UNIFIED_SPIKE_ERR_NULL_ARGUMENT, "context or out is null");
    *out = ctx->operations;
    return UNIFIED_SPIKE_OK;
}

EXPORT int32_t unified_spike_add_checked(unified_spike_context *ctx, int32_t a, int32_t b, int32_t *out) {
    if (ctx == NULL || out == NULL) return fail(UNIFIED_SPIKE_ERR_NULL_ARGUMENT, "context or out is null");
    int32_t sum;
    if (__builtin_add_overflow(a, b, &sum)) return fail(UNIFIED_SPIKE_ERR_OVERFLOW, "int32 overflow");
    *out = sum;
    ctx->operations++;
    return UNIFIED_SPIKE_OK;
}

EXPORT int32_t unified_spike_fnv1a64(unified_spike_context *ctx, const uint8_t *data, uint64_t len, uint64_t *out) {
    if (ctx == NULL || out == NULL || (data == NULL && len != 0))
        return fail(UNIFIED_SPIKE_ERR_NULL_ARGUMENT, "context, data or out is null");
    uint64_t hash = 0xcbf29ce484222325ull;
    for (uint64_t i = 0; i < len; i++) {
        hash ^= data[i];
        hash *= 0x100000001b3ull;
    }
    *out = hash;
    ctx->operations++;
    return UNIFIED_SPIKE_OK;
}

EXPORT int32_t unified_spike_luma(unified_spike_context *ctx, const uint32_t *argb, uint64_t count,
                                  uint8_t *out, uint64_t out_len) {
    if (ctx == NULL || ((argb == NULL || out == NULL) && count != 0))
        return fail(UNIFIED_SPIKE_ERR_NULL_ARGUMENT, "context, argb or out is null");
    if (out_len < count) return fail(UNIFIED_SPIKE_ERR_BUFFER_TOO_SMALL, "output buffer too small");
    for (uint64_t i = 0; i < count; i++) {
        uint32_t p = argb[i];
        out[i] = (uint8_t) ((54u * ((p >> 16) & 0xffu) + 183u * ((p >> 8) & 0xffu) + 19u * (p & 0xffu)) >> 8);
    }
    ctx->operations++;
    return UNIFIED_SPIKE_OK;
}

EXPORT int32_t unified_spike_debug_panic(unified_spike_context *ctx) {
    (void) ctx;
    return fail(UNIFIED_SPIKE_ERR_PANIC, "panic: requested by test (C stand-in, no real panic)");
}

EXPORT uint64_t unified_spike_last_error(char *buffer, uint64_t capacity) {
    size_t length = strlen(last_error);
    if (buffer != NULL && capacity > 0) {
        size_t n = length < capacity - 1 ? length : (size_t) (capacity - 1);
        memcpy(buffer, last_error, n);
        buffer[n] = '\0';
    }
    return length;
}
