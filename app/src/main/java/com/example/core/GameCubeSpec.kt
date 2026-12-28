package com.example.core

object GameCubeSpec {
    const val DVD_MAGIC_WORD: Long = 0xC2339F3DL
    const val BOOT_HEADER_SIZE: Int = 0x440
    const val DOL_HEADER_SIZE: Int = 0x100
    const val FST_ENTRY_SIZE: Int = 12
    const val STANDARD_GCM_SIZE: Long = 1_459_978_240L

    // Offsets inside the Boot Header (big-endian)
    const val OFFSET_GAME_CODE = 0x0000
    const val OFFSET_MAKER_CODE = 0x0004
    const val OFFSET_DISC_ID = 0x0006
    const val OFFSET_VERSION = 0x0007
    const val OFFSET_AUDIO_STREAMING = 0x0008
    const val OFFSET_STREAM_BUFFER_SIZE = 0x0009
    const val OFFSET_DVD_MAGIC = 0x001C
    const val OFFSET_GAME_NAME = 0x0020
    const val GAME_NAME_MAX_LENGTH = 992
    const val OFFSET_DEBUG_MONITOR = 0x0400
    const val OFFSET_DOL_OFFSET = 0x0420
    const val OFFSET_FST_OFFSET = 0x0424
    const val OFFSET_FST_SIZE = 0x0428
    const val OFFSET_FST_MAX_SIZE = 0x042C
    const val OFFSET_USER_POSITION = 0x0430
    const val OFFSET_USER_LENGTH = 0x0434
}
