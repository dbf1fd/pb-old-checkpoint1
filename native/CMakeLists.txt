cmake_minimum_required(VERSION 3.20)
project(shootingpoint_runtime LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)
endif()

set(IMGUI_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/imgui")
if(NOT EXISTS "${IMGUI_DIR}/imgui.cpp")
    message(FATAL_ERROR "Dear ImGui missing. Run: git clone --depth 1 --branch docking https://github.com/ocornut/imgui.git third_party/imgui")
endif()

add_library(imgui STATIC
    "${IMGUI_DIR}/imgui.cpp"
    "${IMGUI_DIR}/imgui_draw.cpp"
    "${IMGUI_DIR}/imgui_tables.cpp"
    "${IMGUI_DIR}/imgui_widgets.cpp"
    "${IMGUI_DIR}/backends/imgui_impl_win32.cpp"
    "${IMGUI_DIR}/backends/imgui_impl_dx11.cpp"
)
target_include_directories(imgui PUBLIC "${IMGUI_DIR}" "${IMGUI_DIR}/backends")
target_compile_definitions(imgui PUBLIC UNICODE _UNICODE)
target_link_libraries(imgui PUBLIC d3d11)

add_executable(shootingpoint_runtime WIN32
    src/main.cpp
    src/cdp.cpp
    src/ws.cpp
    src/browser.cpp
    src/overlay.cpp
    src/aim.cpp
    src/input.cpp
    src/license.cpp
)

target_include_directories(shootingpoint_runtime PRIVATE src)
target_link_libraries(shootingpoint_runtime PRIVATE
    imgui
    d3d11 dxgi dcomp dwmapi
    winhttp bcrypt crypt32
    shell32 shcore user32 gdi32 ws2_32
)
target_compile_definitions(shootingpoint_runtime PRIVATE
    UNICODE _UNICODE NOMINMAX WIN32_LEAN_AND_MEAN _CRT_SECURE_NO_WARNINGS
)
if(MSVC)
    target_compile_options(shootingpoint_runtime PRIVATE /W4 /utf-8 /permissive-)
    target_compile_options(imgui PRIVATE /utf-8)
endif()

option(PBS_DMA "Enable the optional vmm.dll DMA backend" OFF)
if(PBS_DMA)
    target_compile_definitions(shootingpoint_runtime PRIVATE PBS_DMA=1)
endif()

set_target_properties(shootingpoint_runtime PROPERTIES OUTPUT_NAME "shootingpoint_runtime")

# Managed bootstrap helper: ImGui overlay behind a flat C ABI.
add_library(pbs_overlay SHARED
    src/overlay_dll.cpp
    src/overlay.cpp
)
target_include_directories(pbs_overlay PRIVATE src)
target_link_libraries(pbs_overlay PRIVATE imgui d3d11 dxgi dcomp dwmapi user32 gdi32)
target_compile_definitions(pbs_overlay PRIVATE
    UNICODE _UNICODE NOMINMAX WIN32_LEAN_AND_MEAN _CRT_SECURE_NO_WARNINGS
)
if(MSVC)
    target_compile_options(pbs_overlay PRIVATE /W4 /utf-8 /permissive-)
endif()
set_target_properties(pbs_overlay PROPERTIES OUTPUT_NAME "pbs_overlay")
