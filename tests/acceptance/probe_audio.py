"""Validate a specific OpenAL Soft library in a subprocess before Minecraft starts."""

import ctypes
import sys

NULL_DEVICES = ("No Output", "OpenAL Soft on No Output")


def main():
    library = ctypes.CDLL(sys.argv[1])
    library.alcGetString.argtypes = [ctypes.c_void_p, ctypes.c_int]
    library.alcGetString.restype = ctypes.c_char_p
    library.alcOpenDevice.argtypes = [ctypes.c_char_p]
    library.alcOpenDevice.restype = ctypes.c_void_p
    library.alcCloseDevice.argtypes = [ctypes.c_void_p]
    library.alcCreateContext.argtypes = [ctypes.c_void_p, ctypes.c_void_p]
    library.alcCreateContext.restype = ctypes.c_void_p
    library.alcDestroyContext.argtypes = [ctypes.c_void_p]
    device = library.alcOpenDevice(None)
    if not device:
        raise SystemExit("OpenAL did not open a playback device")
    try:
        name = (library.alcGetString(device, 0x1013) or b"").decode("utf-8", errors="replace")
        if name not in NULL_DEVICES:
            raise SystemExit(f"OpenAL playback device is not a verified null device: {name!r}")
        context = library.alcCreateContext(device, None)
        if not context:
            raise SystemExit("OpenAL could not create a null-output mixer context")
        library.alcDestroyContext(context)
        print(f"OpenAL Soft mixer context available on {name}")
    finally:
        library.alcCloseDevice(device)


if __name__ == "__main__":
    main()
