"""Windows acceptance process ownership and desktop prerequisites."""

from contextlib import contextmanager
import ctypes as c
from ctypes import wintypes as w
import getpass
from pathlib import Path
import subprocess
import sys
import time

KILL_ON_JOB_CLOSE = 0x2000
EXTENDED_LIMIT_INFORMATION = 9
BASIC_ACCOUNTING_INFORMATION = 1
WAIT_OBJECT_0 = 0
WAIT_ABANDONED = 0x80


class PrerequisiteError(OSError):
    """The host cannot safely own a graphical test process."""


class BasicLimits(c.Structure):
    _fields_ = [
        ("process_time", c.c_int64), ("job_time", c.c_int64), ("flags", w.DWORD),
        ("min_working_set", c.c_size_t), ("max_working_set", c.c_size_t),
        ("active_process_limit", w.DWORD), ("affinity", c.c_size_t),
        ("priority", w.DWORD), ("scheduling", w.DWORD),
    ]


class ExtendedLimits(c.Structure):
    _fields_ = [
        ("basic", BasicLimits), ("io", c.c_uint64 * 6),
        ("process_memory", c.c_size_t), ("job_memory", c.c_size_t),
        ("peak_process_memory", c.c_size_t), ("peak_job_memory", c.c_size_t),
    ]


class Accounting(c.Structure):
    _fields_ = [("times", c.c_int64 * 4), ("faults", w.DWORD),
                ("total", w.DWORD), ("active", w.DWORD), ("terminated", w.DWORD)]


def win_api(library, name, result, *arguments):
    function = getattr(library, name)
    function.restype = result
    function.argtypes = arguments
    return function


def interactive_desktop():
    user = c.WinDLL("user32", use_last_error=True)
    open_desktop = win_api(user, "OpenInputDesktop", w.HANDLE, w.DWORD, w.BOOL, w.DWORD)
    close = win_api(user, "CloseDesktop", w.BOOL, w.HANDLE)
    handle = open_desktop(0, False, 0x0001)  # DESKTOP_READOBJECTS
    if not handle:
        return False
    close(handle)
    return True


@contextmanager
def graphical_slot(timeout):
    kernel = c.WinDLL("kernel32", use_last_error=True)
    create = win_api(kernel, "CreateMutexW", w.HANDLE, c.c_void_p, w.BOOL, w.LPCWSTR)
    wait = win_api(kernel, "WaitForSingleObject", w.DWORD, w.HANDLE, w.DWORD)
    release = win_api(kernel, "ReleaseMutex", w.BOOL, w.HANDLE)
    close = win_api(kernel, "CloseHandle", w.BOOL, w.HANDLE)
    handle = create(None, False, f"Global\\Unified.Acceptance.{getpass.getuser()}")
    if not handle:
        raise PrerequisiteError(f"cannot create Windows game slot: {c.WinError(c.get_last_error())}")
    try:
        if wait(handle, int(min(timeout * 1000, 0xFFFFFFFE))) not in (WAIT_OBJECT_0, WAIT_ABANDONED):
            raise PrerequisiteError("Windows game slot unavailable")
        try:
            yield
        finally:
            release(handle)
    finally:
        close(handle)


def launch(command, output, timeout, env, cwd):
    kernel = c.WinDLL("kernel32", use_last_error=True)
    create = win_api(kernel, "CreateJobObjectW", w.HANDLE, c.c_void_p, w.LPCWSTR)
    configure = win_api(kernel, "SetInformationJobObject", w.BOOL, w.HANDLE, c.c_int, c.c_void_p, w.DWORD)
    query = win_api(kernel, "QueryInformationJobObject", w.BOOL, w.HANDLE, c.c_int, c.c_void_p, w.DWORD, c.c_void_p)
    terminate = win_api(kernel, "TerminateJobObject", w.BOOL, w.HANDLE, w.UINT)
    open_process = win_api(kernel, "OpenProcess", w.HANDLE, w.DWORD, w.BOOL, w.DWORD)
    assign = win_api(kernel, "AssignProcessToJobObject", w.BOOL, w.HANDLE, w.HANDLE)
    close = win_api(kernel, "CloseHandle", w.BOOL, w.HANDLE)
    job = create(None, None)
    if not job:
        raise PrerequisiteError(f"cannot create Windows Job Object: {c.WinError(c.get_last_error())}")
    try:
        limits = ExtendedLimits()
        limits.basic.flags = KILL_ON_JOB_CLOSE
        if not configure(job, EXTENDED_LIMIT_INFORMATION, c.byref(limits), c.sizeof(limits)):
            raise PrerequisiteError(f"cannot set Windows cleanup policy: {c.WinError(c.get_last_error())}")
        # The bootstrap blocks on stdin until it belongs to the job, then starts Gradle.
        bootstrap = [sys.executable, str(Path(__file__).resolve()), *command]
        with subprocess.Popen(bootstrap, cwd=cwd, env=env, stdin=subprocess.PIPE,
                              stdout=output, stderr=subprocess.STDOUT) as process:
            try:
                handle = open_process(0x0101, False, process.pid)  # SET_QUOTA | TERMINATE
                if not handle:
                    raise PrerequisiteError(f"cannot open Windows test bootstrap: {c.WinError(c.get_last_error())}")
                try:
                    if not assign(job, handle):
                        raise PrerequisiteError(f"cannot assign Windows Job Object: {c.WinError(c.get_last_error())}")
                finally:
                    close(handle)
                process.stdin.write(b"1")
                process.stdin.close()
                timed_out = False
                try:
                    process.wait(timeout=timeout)
                except subprocess.TimeoutExpired:
                    timed_out = True
            finally:
                process.stdin.close()
                terminate(job, 1)
                process.wait(timeout=5)
            accounting = Accounting()
            deadline = time.monotonic() + 3
            while query(job, BASIC_ACCOUNTING_INFORMATION, c.byref(accounting), c.sizeof(accounting), None):
                if accounting.active == 0:
                    return process.returncode, timed_out, True
                if time.monotonic() >= deadline:
                    break
                time.sleep(0.05)
            return process.returncode, timed_out, False
    finally:
        close(job)


if __name__ == "__main__":
    if sys.stdin.buffer.read(1) != b"1":
        sys.exit(125)
    sys.exit(subprocess.call(sys.argv[1:], stdin=subprocess.DEVNULL))
