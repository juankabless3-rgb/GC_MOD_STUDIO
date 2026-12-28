#include <jni.h>
#include <cstdint>
#include <cstring>
#include <string>

namespace {
constexpr uint32_t kGcDvdMagic = 0xC2339F3Du;

inline uint32_t read_be32(const uint8_t* data) {
    return (static_cast<uint32_t>(data[0]) << 24) |
           (static_cast<uint32_t>(data[1]) << 16) |
           (static_cast<uint32_t>(data[2]) << 8) |
           static_cast<uint32_t>(data[3]);
}

uint32_t compute_crc32_chunk(uint32_t crc, const uint8_t* buf, size_t len) {
    crc = ~crc;
    for (size_t i = 0; i < len; ++i) {
        crc ^= buf[i];
        for (int b = 0; b < 8; ++b) {
            crc = (crc >> 1) ^ (0xEDB88320u & (-(crc & 1u)));
        }
    }
    return ~crc;
}
}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_core_NativeIsoBridge_nativeVerifyMagic(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray headerBytes
) {
    if (headerBytes == nullptr) return JNI_FALSE;
    const jsize len = env->GetArrayLength(headerBytes);
    if (len < 0x20) return JNI_FALSE;

    jbyte buf[0x20];
    env->GetByteArrayRegion(headerBytes, 0, 0x20, buf);
    const uint32_t magic = read_be32(reinterpret_cast<const uint8_t*>(buf + 0x1C));
    return magic == kGcDvdMagic ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_core_NativeIsoBridge_nativeUpdateCrc32(
    JNIEnv* env,
    jobject /* thiz */,
    jlong currentCrc,
    jbyteArray chunk,
    jint length
) {
    if (chunk == nullptr || length <= 0) return currentCrc;
    const jsize arrayLen = env->GetArrayLength(chunk);
    const jint safeLen = length < arrayLen ? length : arrayLen;
    jbyte* ptr = env->GetByteArrayElements(chunk, nullptr);
    if (ptr == nullptr) return currentCrc;

    const uint32_t updated = compute_crc32_chunk(
        static_cast<uint32_t>(currentCrc & 0xFFFFFFFFu),
        reinterpret_cast<const uint8_t*>(ptr),
        static_cast<size_t>(safeLen)
    );
    env->ReleaseByteArrayElements(chunk, ptr, JNI_ABORT);
    return static_cast<jlong>(updated);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_core_NativeIsoBridge_nativeReadFstEntryCount(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray fstRootEntry
) {
    if (fstRootEntry == nullptr) return 0;
    const jsize len = env->GetArrayLength(fstRootEntry);
    if (len < 12) return 0;
    jbyte buf[12];
    env->GetByteArrayRegion(fstRootEntry, 0, 12, buf);
    const uint32_t count = read_be32(reinterpret_cast<const uint8_t*>(buf + 8));
    return static_cast<jint>(count);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_core_NativeIsoBridge_nativeEngineVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    return env->NewStringUTF("GCM-Native-CPP17 v1.0.0");
}
