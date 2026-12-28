package com.example.core

/**
 * Bridge to the optional C++17 NDK engine located in app/src/main/cpp/gc_iso_native.cpp.
 * In environments without NDK/CMake installed, safely falls back to the byte-exact Kotlin engine
 * and transparently reports the real active backend.
 */
object NativeIsoBridge {
    private val isNativeLoaded: Boolean = try {
        System.loadLibrary("gcm_iso_engine")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    val activeBackend: EngineBackend
        get() = if (isNativeLoaded) EngineBackend.NATIVE_NDK else EngineBackend.KOTLIN_JVM

    val engineVersion: String
        get() = if (isNativeLoaded) {
            nativeEngineVersion()
        } else {
            "GCM-JVM-ByteExact v1.0.0"
        }

    fun isNativeLibraryLoaded(): Boolean = isNativeLoaded

    fun verifyMagic(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 0x20) return false
        return if (isNativeLoaded) {
            nativeVerifyMagic(headerBytes)
        } else {
            val magic = BinaryUtils.readUInt32BE(headerBytes, GameCubeSpec.OFFSET_DVD_MAGIC)
            magic == GameCubeSpec.DVD_MAGIC_WORD
        }
    }

    fun readFstEntryCount(rootEntry: ByteArray): Int {
        if (rootEntry.size < GameCubeSpec.FST_ENTRY_SIZE) return 0
        return if (isNativeLoaded) {
            nativeReadFstEntryCount(rootEntry)
        } else {
            BinaryUtils.readUInt32BE(rootEntry, 8).toInt()
        }
    }

    private external fun nativeVerifyMagic(headerBytes: ByteArray): Boolean
    private external fun nativeUpdateCrc32(currentCrc: Long, chunk: ByteArray, length: Int): Long
    private external fun nativeReadFstEntryCount(fstRootEntry: ByteArray): Int
    private external fun nativeEngineVersion(): String
}
