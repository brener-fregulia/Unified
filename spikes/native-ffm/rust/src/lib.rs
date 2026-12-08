//! MDA0 native bridge spike: `abi/unified_spike.h` (ABI version 1) implemented in Rust.
//!
//! Development-only; never part of a production module. Rules (see the header):
//! C ABI only, status codes, caller-owned buffers, one opaque context with one
//! destroy function, no callbacks into the JVM, no threads, and no panic across
//! the boundary: every exported function runs inside [`guard`].

use std::cell::RefCell;
use std::ffi::c_char;
use std::panic::{self, AssertUnwindSafe};

pub const ABI_VERSION: u32 = 1;

pub const OK: i32 = 0;
pub const ERR_NULL_ARGUMENT: i32 = 1;
pub const ERR_INVALID_ARGUMENT: i32 = 2;
pub const ERR_OVERFLOW: i32 = 3;
pub const ERR_BUFFER_TOO_SMALL: i32 = 4;
pub const ERR_ABI_MISMATCH: i32 = 5;
pub const ERR_PANIC: i32 = 100;

/// Library-owned state behind the opaque `unified_spike_context *`.
pub struct Context {
    operations: u64,
}

type Failure = (i32, String);

thread_local! {
    static LAST_ERROR: RefCell<String> = const { RefCell::new(String::new()) };
}

fn set_last_error(message: String) {
    // During thread teardown the slot may be gone; the status code still reports the failure.
    let _ = LAST_ERROR.try_with(|slot| *slot.borrow_mut() = message);
}

/// Runs `body`, turning its error or a panic into a status code and the thread's last error.
fn guard(body: impl FnOnce() -> Result<(), Failure>) -> i32 {
    match panic::catch_unwind(AssertUnwindSafe(body)) {
        Ok(Ok(())) => OK,
        Ok(Err((status, message))) => {
            set_last_error(message);
            status
        }
        Err(payload) => {
            let message = payload
                .downcast_ref::<&str>()
                .map(|s| (*s).to_owned())
                .or_else(|| payload.downcast_ref::<String>().cloned())
                .unwrap_or_else(|| "unknown panic payload".to_owned());
            set_last_error(format!("panic: {message}"));
            ERR_PANIC
        }
    }
}

fn null(what: &str) -> Failure {
    (ERR_NULL_ARGUMENT, format!("{what} is null"))
}

/// A slice over caller memory, rejecting null pointers (unless empty) and sizes over `isize::MAX` bytes.
///
/// # Safety
/// When non-null, `ptr` must be valid for reads of `len` elements for the duration of the call.
unsafe fn slice<'a, T>(ptr: *const T, len: u64, what: &str) -> Result<&'a [T], Failure> {
    if len == 0 {
        return Ok(&[]);
    }
    if ptr.is_null() {
        return Err(null(what));
    }
    let bytes = len.checked_mul(size_of::<T>() as u64);
    match (usize::try_from(len), bytes) {
        (Ok(n), Some(b)) if b <= isize::MAX as u64 => Ok(unsafe { std::slice::from_raw_parts(ptr, n) }),
        _ => Err((ERR_INVALID_ARGUMENT, format!("{what} length {len} is too large"))),
    }
}

/// # Safety
/// Same as [`slice`], for writes; the region must not overlap any other slice of the call.
unsafe fn slice_mut<'a, T>(ptr: *mut T, len: u64, what: &str) -> Result<&'a mut [T], Failure> {
    if len == 0 {
        return Ok(&mut []);
    }
    if ptr.is_null() {
        return Err(null(what));
    }
    let bytes = len.checked_mul(size_of::<T>() as u64);
    match (usize::try_from(len), bytes) {
        (Ok(n), Some(b)) if b <= isize::MAX as u64 => Ok(unsafe { std::slice::from_raw_parts_mut(ptr, n) }),
        _ => Err((ERR_INVALID_ARGUMENT, format!("{what} length {len} is too large"))),
    }
}

pub fn fnv1a64(bytes: &[u8]) -> u64 {
    let mut hash: u64 = 0xcbf2_9ce4_8422_2325;
    for &b in bytes {
        hash ^= u64::from(b);
        hash = hash.wrapping_mul(0x0000_0100_0000_01b3);
    }
    hash
}

pub fn luma(argb: &[u32], out: &mut [u8]) {
    for (p, o) in argb.iter().zip(out.iter_mut()) {
        let r = (p >> 16) & 0xff;
        let g = (p >> 8) & 0xff;
        let b = p & 0xff;
        *o = ((54 * r + 183 * g + 19 * b) >> 8) as u8;
    }
}

#[unsafe(no_mangle)]
pub extern "C" fn unified_spike_abi_version() -> u32 {
    ABI_VERSION
}

/// # Safety
/// `out` must be null or valid for one pointer write.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_context_create(abi_version: u32, out: *mut *mut Context) -> i32 {
    guard(|| {
        if out.is_null() {
            return Err(null("out"));
        }
        unsafe { out.write(std::ptr::null_mut()) };
        if abi_version != ABI_VERSION {
            return Err((
                ERR_ABI_MISMATCH,
                format!("caller expects ABI {abi_version}, library implements {ABI_VERSION}"),
            ));
        }
        let ctx = Box::into_raw(Box::new(Context { operations: 0 }));
        unsafe { out.write(ctx) };
        Ok(())
    })
}

/// # Safety
/// `ctx` must be null or a context from `unified_spike_context_create` not destroyed before.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_context_destroy(ctx: *mut Context) {
    if !ctx.is_null() {
        drop(unsafe { Box::from_raw(ctx) });
    }
}

/// # Safety
/// `ctx` must be null or a live context; `out` null or valid for one write.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_context_operations(ctx: *const Context, out: *mut u64) -> i32 {
    guard(|| {
        let ctx = unsafe { ctx.as_ref() }.ok_or_else(|| null("context"))?;
        if out.is_null() {
            return Err(null("out"));
        }
        unsafe { out.write(ctx.operations) };
        Ok(())
    })
}

/// # Safety
/// `ctx` must be null or a live context used by one thread at a time; `out` null or valid for one write.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_add_checked(ctx: *mut Context, a: i32, b: i32, out: *mut i32) -> i32 {
    guard(|| {
        let ctx = unsafe { ctx.as_mut() }.ok_or_else(|| null("context"))?;
        if out.is_null() {
            return Err(null("out"));
        }
        // ok_or_else, not ok_or: an eager ok_or allocated the message on every call, success included (MDA1a finding).
        let sum = a.checked_add(b).ok_or_else(|| (ERR_OVERFLOW, "int32 overflow".to_owned()))?;
        unsafe { out.write(sum) };
        ctx.operations += 1;
        Ok(())
    })
}

/// # Safety
/// `ctx` as above; `data` null (only with `len == 0`) or valid for `len` bytes; `out` valid for one write.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_fnv1a64(ctx: *mut Context, data: *const u8, len: u64, out: *mut u64) -> i32 {
    guard(|| {
        let ctx = unsafe { ctx.as_mut() }.ok_or_else(|| null("context"))?;
        if out.is_null() {
            return Err(null("out"));
        }
        let bytes = unsafe { slice(data, len, "data") }?;
        unsafe { out.write(fnv1a64(bytes)) };
        ctx.operations += 1;
        Ok(())
    })
}

/// # Safety
/// `ctx` as above; `argb` valid for `count` reads and `out` for `out_len` writes; the two do not overlap.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_luma(
    ctx: *mut Context,
    argb: *const u32,
    count: u64,
    out: *mut u8,
    out_len: u64,
) -> i32 {
    guard(|| {
        let ctx = unsafe { ctx.as_mut() }.ok_or_else(|| null("context"))?;
        if out_len < count {
            return Err((ERR_BUFFER_TOO_SMALL, "output buffer too small".to_owned()));
        }
        let pixels = unsafe { slice(argb, count, "argb") }?;
        let target = unsafe { slice_mut(out, count, "out") }?;
        luma(pixels, target);
        ctx.operations += 1;
        Ok(())
    })
}

/// Test hook: a real panic, caught at the boundary.
///
/// # Safety
/// No requirement on `ctx`; it is not used.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_debug_panic(_ctx: *mut Context) -> i32 {
    guard(|| panic!("requested by test"))
}

/// # Safety
/// `buffer` must be null (only with `capacity == 0`) or valid for `capacity` byte writes.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn unified_spike_last_error(buffer: *mut c_char, capacity: u64) -> u64 {
    LAST_ERROR
        .try_with(|slot| {
            let message = slot.borrow();
            let bytes = message.as_bytes();
            if !buffer.is_null() && capacity > 0 {
                let room = usize::try_from(capacity - 1).unwrap_or(usize::MAX);
                let n = bytes.len().min(room);
                unsafe {
                    std::ptr::copy_nonoverlapping(bytes.as_ptr(), buffer.cast::<u8>(), n);
                    buffer.add(n).write(0);
                }
            }
            bytes.len() as u64
        })
        .unwrap_or(0)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn context() -> *mut Context {
        let mut ctx = std::ptr::null_mut();
        assert_eq!(unsafe { unified_spike_context_create(ABI_VERSION, &mut ctx) }, OK);
        ctx
    }

    fn last_error() -> String {
        let mut buf = [0 as c_char; 128];
        let n = unsafe { unified_spike_last_error(buf.as_mut_ptr(), buf.len() as u64) } as usize;
        let bytes: Vec<u8> = buf[..n.min(127)].iter().map(|&c| c as u8).collect();
        String::from_utf8(bytes).unwrap()
    }

    #[test]
    fn fnv_known_vectors() {
        assert_eq!(fnv1a64(b""), 0xcbf2_9ce4_8422_2325);
        assert_eq!(fnv1a64(b"a"), 0xaf63_dc4c_8601_ec8c);
        assert_eq!(fnv1a64(b"foobar"), 0x8594_4171_f739_67e8);
    }

    #[test]
    fn luma_extremes() {
        let mut out = [0u8; 4];
        luma(&[0xff00_0000, 0xffff_ffff, 0xffff_0000, 0x0000_ff00], &mut out);
        assert_eq!(out, [0, 255, 53, 182]);
    }

    #[test]
    fn abi_mismatch_and_null_out() {
        let mut ctx = std::ptr::null_mut();
        assert_eq!(unsafe { unified_spike_context_create(ABI_VERSION + 1, &mut ctx) }, ERR_ABI_MISMATCH);
        assert!(ctx.is_null());
        assert_eq!(unsafe { unified_spike_context_create(ABI_VERSION, std::ptr::null_mut()) }, ERR_NULL_ARGUMENT);
    }

    #[test]
    fn overflow_is_an_error_with_message() {
        let ctx = context();
        let mut out = 0;
        assert_eq!(unsafe { unified_spike_add_checked(ctx, i32::MAX, 1, &mut out) }, ERR_OVERFLOW);
        assert_eq!(last_error(), "int32 overflow");
        assert_eq!(unsafe { unified_spike_add_checked(ctx, 2, 3, &mut out) }, OK);
        assert_eq!(out, 5);
        let mut ops = 0;
        assert_eq!(unsafe { unified_spike_context_operations(ctx, &mut ops) }, OK);
        assert_eq!(ops, 1);
        unsafe { unified_spike_context_destroy(ctx) };
    }

    #[test]
    fn panic_is_caught() {
        let ctx = context();
        assert_eq!(unsafe { unified_spike_debug_panic(ctx) }, ERR_PANIC);
        assert_eq!(last_error(), "panic: requested by test");
        unsafe { unified_spike_context_destroy(ctx) };
    }

    #[test]
    fn null_and_small_buffers() {
        let ctx = context();
        let mut hash = 0;
        assert_eq!(unsafe { unified_spike_fnv1a64(ctx, std::ptr::null(), 0, &mut hash) }, OK);
        assert_eq!(unsafe { unified_spike_fnv1a64(ctx, std::ptr::null(), 3, &mut hash) }, ERR_NULL_ARGUMENT);
        let pixels = [0u32; 4];
        let mut out = [0u8; 2];
        let status = unsafe { unified_spike_luma(ctx, pixels.as_ptr(), 4, out.as_mut_ptr(), 2) };
        assert_eq!(status, ERR_BUFFER_TOO_SMALL);
        unsafe { unified_spike_context_destroy(ctx) };
    }
}
