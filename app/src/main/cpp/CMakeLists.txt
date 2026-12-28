cmake_minimum_required(VERSION 3.22.1)
project("gcm_iso_engine")

add_library(
    gcm_iso_engine
    SHARED
    gc_iso_native.cpp
)

find_library(
    log-lib
    log
)

target_link_libraries(
    gcm_iso_engine
    ${log-lib}
)
