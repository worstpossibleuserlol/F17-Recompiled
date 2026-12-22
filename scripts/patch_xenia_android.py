#!/usr/bin/env python3
"""Apply reproducible Android adaptations to the pinned Xeo/Xenia source tree.

The current ARM64-capable Xenia revision uses console.h and console_posix.cc;
it has no ConsoleWindow class, so this patcher does not inject a terminal stub.
It wires Xeo's Android HID driver into the app's actual input factory, adds
ARM64 A64 CPU sources to the Android target, and guards optional source files
that are absent from the pinned upstream revision."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
XEO = ROOT / "runtime" / "xeo"
CMAKE = XEO / "app" / "src" / "main" / "cpp" / "CMakeLists.txt"
XENIA = XEO / "xenia-upstream"
# Xeo's pinned Xenia revision uses the console.h / console_posix.cc interface;
# it no longer has a ConsoleWindow class or needs an Android terminal stub.

OLD_PATCHER_BLOCK = """set(XE_PATCHER_SRCS
  ${XE_SRC}/xenia/patcher/patch_db.cc
  ${XE_SRC}/xenia/patcher/patcher.cc
  ${XE_SRC}/xenia/patcher/plugin_loader.cc
)"""
NEW_PATCHER_BLOCK = """# The pinned upstream Xenia revision does not ship optional game-patcher sources.
# Enable them only when the complete source set is supplied by a compatible fork.
if(EXISTS "${XE_SRC}/xenia/patcher/patch_db.cc" AND
   EXISTS "${XE_SRC}/xenia/patcher/patcher.cc" AND
   EXISTS "${XE_SRC}/xenia/patcher/plugin_loader.cc")
  set(XE_PATCHER_SRCS
    ${XE_SRC}/xenia/patcher/patch_db.cc
    ${XE_SRC}/xenia/patcher/patcher.cc
    ${XE_SRC}/xenia/patcher/plugin_loader.cc
  )
else()
  set(XE_PATCHER_SRCS)
  message(STATUS "Optional Xenia game-patcher sources unavailable; disabling that component.")
endif()"""

APP_MAIN = XENIA / "src" / "xenia" / "app" / "xenia_main.cc"
ANDROID_HID_HEADER = XENIA / "src" / "xenia" / "hid" / "android_input_driver.h"
JNI_SOURCE = XEO / "app" / "src" / "main" / "cpp" / "jni" / "windowed_app_jni.cc"
SCALING_JNI_FUNCTION = """
JNIEXPORT jboolean JNICALL
Java_org_adars_xeo_emulator_EmulatorActivity_nativeSetDisplayScaling(
    JNIEnv* /*env*/, jobject /*activity*/, jint effect,
    jfloat fsr_sharpness, jfloat cas_sharpness, jboolean dither) {
  xe::Emulator* emulator = xe::GetActiveEmulator();
  if (!emulator) {
    return JNI_FALSE;
  }
  xe::gpu::GraphicsSystem* graphics_system = emulator->graphics_system();
  xe::ui::Presenter* presenter =
      graphics_system ? graphics_system->presenter() : nullptr;
  if (!presenter) {
    return JNI_FALSE;
  }

  auto config = presenter->GetGuestOutputPaintConfigFromUIThread();
  using Effect = xe::ui::Presenter::GuestOutputPaintConfig::Effect;
  switch (effect) {
    case 0:
      config.SetEffect(Effect::kBilinear);
      break;
    case 1:
      config.SetEffect(Effect::kFsr);
      break;
    case 2:
      config.SetEffect(Effect::kCas);
      break;
    default:
      return JNI_FALSE;
  }
  config.SetFsrSharpnessReduction(fsr_sharpness);
  config.SetCasAdditionalSharpness(cas_sharpness);
  config.SetDither(dither == JNI_TRUE);
  presenter->SetGuestOutputPaintConfigFromUIThread(config);
  return JNI_TRUE;
}
"""
OLD_APP_FLUSH = "  xe::FlushLog();"
NEW_APP_FLUSH = "  xe::ShutdownLogging();"

OLD_WINDOW_SIZE_DECLS = """DECLARE_int32(window_size_x);
DECLARE_int32(window_size_y);"""
NEW_WINDOW_SIZE_DEFS = """DEFINE_int32(window_size_x, 1280,
             "Initial Android window width in pixels.", "Display");
DEFINE_int32(window_size_y, 720,
             "Initial Android window height in pixels.", "Display");"""

GAME_REGION_FUNCTION = """uint32_t xeXGetGameRegion() {
  static uint32_t constexpr table[] = {
      0xFFFFu, 0x03FFu, 0x02FEu, 0x02FEu, 0x03FFu, 0x02FEu, 0x0201u, 0x03FFu,
      0x02FEu, 0x02FEu, 0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu, 0x02FEu, 0x03FFu,
      0x00FFu, 0xFFFFu, 0x02FEu, 0x03FFu, 0x0102u, 0x03FFu, 0x03FFu, 0x02FEu,
      0x02FEu, 0x02FEu, 0x03FFu, 0x03FFu, 0x03FFu, 0x02FEu, 0x03FFu, 0x02FEu,
      0x02FEu, 0x02FEu, 0x02FEu, 0x02FEu, 0x02FEu, 0x02FEu, 0x03FFu, 0x03FFu,
      0x03FFu, 0x02FEu, 0x02FEu, 0x03FFu, 0x02FEu, 0x02FEu, 0x03FFu, 0x03FFu,
      0x03FFu, 0x02FEu, 0x02FEu, 0x03FFu, 0x03FFu, 0x0101u, 0x03FFu, 0x03FFu,
      0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu, 0x02FEu, 0x02FEu, 0x02FEu, 0x02FEu,
      0x03FFu, 0x03FFu, 0x02FEu, 0x02FEu, 0x03FFu, 0x0102u, 0x03FFu, 0x00FFu,
      0x03FFu, 0x03FFu, 0x02FEu, 0x02FEu, 0x0201u, 0x03FFu, 0x03FFu, 0x03FFu,
      0x03FFu, 0x03FFu, 0x02FEu, 0x03FFu, 0x02FEu, 0x03FFu, 0x03FFu, 0x02FEu,
      0x02FEu, 0x03FFu, 0x02FEu, 0x03FFu, 0x02FEu, 0x02FEu, 0xFFFFu, 0x03FFu,
      0x03FFu, 0x03FFu, 0x03FFu, 0x02FEu, 0x03FFu, 0x03FFu, 0x02FEu, 0x00FFu,
      0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu, 0x03FFu};
  const auto country = static_cast<uint8_t>(cvars::user_country);
  return country < xe::countof(table) ? table[country] : 0xFFFFu;
}

dword_result_t XGetGameRegion_entry() { return xeXGetGameRegion(); }
DECLARE_XAM_EXPORT1(XGetGameRegion, kNone, kStub);"""

OLD_HID_INPUT_TYPE = """  X_RESULT GetKeystroke(uint32_t user_index, uint32_t flags,
                        X_INPUT_KEYSTROKE* out_keystroke) override;

  static void SetButtonState"""
NEW_HID_INPUT_TYPE = """  X_RESULT GetKeystroke(uint32_t user_index, uint32_t flags,
                        X_INPUT_KEYSTROKE* out_keystroke) override;
  InputType GetInputType() const override { return InputType::Controller; }

  static void SetButtonState"""

OLD_APP_BLOCK = """set(XE_APP_SRCS
  ${XE_SRC}/xenia/app/xenia_main.cc
  ${XE_SRC}/xenia/app/emulator_window.cc
  ${XE_SRC}/xenia/app/discord/discord_presence.cc
  ${XE_SRC}/xenia/app/console_settings_dialog.cc
  ${XE_SRC}/xenia/app/profile_dialogs.cc
)"""
NEW_APP_BLOCK = """set(XE_APP_SRCS
  ${XE_SRC}/xenia/app/xenia_main.cc
  ${XE_SRC}/xenia/app/emulator_window.cc
  ${XE_SRC}/xenia/app/discord/discord_presence.cc
)
foreach(_optional_app_src
    "${XE_SRC}/xenia/app/console_settings_dialog.cc"
    "${XE_SRC}/xenia/app/profile_dialogs.cc")
  if(EXISTS "${_optional_app_src}")
    list(APPEND XE_APP_SRCS "${_optional_app_src}")
  else()
    message(STATUS "Optional Xenia app source unavailable: ${_optional_app_src}")
  endif()
endforeach()"""

OLD_HID_INCLUDE = """#include "xenia/hid/nop/nop_hid.h"
#if !XE_PLATFORM_ANDROID
#include "xenia/hid/sdl/sdl_hid.h"
#endif  // !XE_PLATFORM_ANDROID"""
NEW_HID_INCLUDE = """#include "xenia/hid/nop/nop_hid.h"
#if XE_PLATFORM_ANDROID
#include "xenia/hid/android_input_driver.h"
#endif  // XE_PLATFORM_ANDROID
#if !XE_PLATFORM_ANDROID
#include "xenia/hid/sdl/sdl_hid.h"
#endif  // !XE_PLATFORM_ANDROID"""

OLD_HID_OPTIONS = """#if XE_PLATFORM_WIN32
#define APU_OPTIONS "[any, nop, sdl, xaudio2]"
#define GPU_OPTIONS "[any, d3d12, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl, winkey, xinput]"
#elif XE_PLATFORM_LINUX
#define APU_OPTIONS "[any, alsa, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#else
#define APU_OPTIONS "[any, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#endif"""
NEW_HID_OPTIONS = """#if XE_PLATFORM_WIN32
#define APU_OPTIONS "[any, nop, sdl, xaudio2]"
#define GPU_OPTIONS "[any, d3d12, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl, winkey, xinput]"
#elif XE_PLATFORM_ANDROID
#define APU_OPTIONS "[any, nop]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, android, nop]"
#elif XE_PLATFORM_LINUX
#define APU_OPTIONS "[any, alsa, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#else
#define APU_OPTIONS "[any, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#endif"""

OLD_HID_FACTORY = """    Factory<hid::InputDriver, ui::Window*, size_t> factory;
#if XE_PLATFORM_WIN32
    factory.Add("xinput", xe::hid::xinput::Create);
#endif  // XE_PLATFORM_WIN32
#if !XE_PLATFORM_ANDROID
    factory.Add("sdl", xe::hid::sdl::Create);
#endif  // !XE_PLATFORM_ANDROID"""
NEW_HID_FACTORY = """    Factory<hid::InputDriver, ui::Window*, size_t> factory;
#if XE_PLATFORM_WIN32
    factory.Add("xinput", xe::hid::xinput::Create);
#endif  // XE_PLATFORM_WIN32
#if XE_PLATFORM_ANDROID
    factory.Add("android", [](ui::Window* window, size_t window_z_order)
                    -> std::unique_ptr<hid::InputDriver> {
      return std::make_unique<xe::hid::AndroidInputDriver>(window, window_z_order);
    });
#endif  // XE_PLATFORM_ANDROID
#if !XE_PLATFORM_ANDROID
    factory.Add("sdl", xe::hid::sdl::Create);
#endif  // !XE_PLATFORM_ANDROID"""

EMULATOR_SOURCE = XENIA / "src" / "xenia" / "emulator.cc"

XAM_INFO_SOURCE = XENIA / "src" / "xenia" / "kernel" / "xam" / "xam_info.cc"
XAM_UI_SOURCE = XENIA / "src" / "xenia" / "kernel" / "xam" / "xam_ui.cc"
ANDROID_WINDOW_SOURCE = XENIA / "src" / "xenia" / "ui" / "window_android.cc"
OLD_WINDOW_RESIZE_CALL = """OnActualSizeUpdate(physical_width, physical_height,
                     WindowResizeAction::kManual, destruction_receiver);"""
NEW_WINDOW_RESIZE_CALL = "OnActualSizeUpdate(physical_width, physical_height, destruction_receiver);"
OLD_XAM_DIALOG_OPEN = "kernel_state()->xam_state()->is_xam_dialog_present_.store(true);"
NEW_XAM_DIALOG_OPEN = "kernel_state()->xam_state()->xam_dialogs_shown_.fetch_add(1, std::memory_order_relaxed);"
OLD_XAM_DIALOG_CLOSE = "kernel_state()->xam_state()->is_xam_dialog_present_.store(false);"
NEW_XAM_DIALOG_CLOSE = "kernel_state()->xam_state()->xam_dialogs_shown_.fetch_sub(1, std::memory_order_relaxed);"
OLD_XAM_XCONFIG_INCLUDE = '#include "xenia/kernel/xconfig.h"'
OLD_AUDIO_FLAGS_READ = """  const auto audio_flags = kernel_state()->xconfig()->ReadSetting<uint32_t>(
      XCONFIG_USER_CATEGORY,
      XCONFIG_USER_CATEGORY_ENTRIES::XCONFIG_USER_AUDIO_FLAGS);"""
NEW_AUDIO_FLAGS_READ = "  const auto audio_flags = cvars::audio_flag;"
OLD_IPTV_ENABLED = """dword_result_t XamIsIptvEnabled_entry() {
  const bool iptv_enabled =
      kernel_state()->xconfig()->ReadSetting<uint32_t>(
          X_CONFIG_CATEGORY::XCONFIG_USER_CATEGORY, XCONFIG_USER_RETAIL_FLAGS) &
      X_RETAIL_FLAGS::IPTVEnabled;

  return !iptv_enabled ? X_E_FAIL : X_ERROR_SUCCESS;
}"""
NEW_IPTV_ENABLED = """dword_result_t XamIsIptvEnabled_entry() {
  // IPTV is not implemented by the Android runtime.
  return X_E_FAIL;
}"""
OLD_IPTV_NAME_FUNCTION = """dword_result_t XamIptvGetServiceName_entry(lpdword_t service_name_ptr) {
  auto address = kernel_state()->xam_state()->GetIptvNameAddress();
  auto buffer = kernel_state()->memory()->TranslateVirtual(address);
  char16_t* data_ptr = reinterpret_cast<char16_t*>(buffer);
  kernel_state()->xconfig()->ReadSetting(
      X_CONFIG_CATEGORY::XCONFIG_IPTV_CATEGORY,
      XCONFIG_IPTV_SERVICE_PROVIDER_NAME, data_ptr);
  if (*data_ptr == u'\\0') {
    xe::string_util::copy_and_swap_truncating(data_ptr, u"Xenia TV", 9);
  }
  *service_name_ptr = address;

  return X_ERROR_SUCCESS;
}"""
NEW_IPTV_NAME_FUNCTION = """dword_result_t XamIptvGetServiceName_entry(lpdword_t service_name_ptr) {
  if (service_name_ptr) {
    *service_name_ptr = 0;
  }
  // IPTV is not implemented by this Android runtime.
  return X_E_FAIL;
}"""
OLD_XAM_INFO_CVAR_MARKER = """DEFINE_bool(staging_mode, 0,
            "Enables preview mode in dashboards to render debug information.",
            "Kernel");"""
NEW_XAM_INFO_CVAR_MARKER = (
    OLD_XAM_INFO_CVAR_MARKER
    + "\nDECLARE_uint32(audio_flag);"
    + "\nDECLARE_int32(user_country);"
)

OLD_XCONFIG_LANGUAGE = """      title_name_ = game_info_database_->GetTitleName(static_cast<XLanguage>(
          kernel_state_->xconfig()->ReadSetting<uint32_t>(
              kernel::XCONFIG_USER_CATEGORY, kernel::XCONFIG_USER_LANGUAGE)));"""
NEW_XCONFIG_LANGUAGE = """      title_name_ = game_info_database_->GetTitleName(
          static_cast<XLanguage>(cvars::user_language));"""

OLD_A64_INCLUDE = """#if XE_ARCH_AMD64
#include "xenia/cpu/backend/x64/x64_backend.h"
#endif  // XE_ARCH"""
NEW_A64_INCLUDE = """#if XE_ARCH_AMD64
#include "xenia/cpu/backend/x64/x64_backend.h"
#elif XE_ARCH_ARM64
#include "xenia/cpu/backend/a64/a64_backend.h"
#endif  // XE_ARCH"""

OLD_A64_FACTORY = """#if XE_ARCH_AMD64
  if (cvars::cpu == "x64") {
    backend.reset(new xe::cpu::backend::x64::X64Backend());
  }
#endif  // XE_ARCH
  if (cvars::cpu == "any") {
    if (!backend) {
#if XE_ARCH_AMD64
      backend.reset(new xe::cpu::backend::x64::X64Backend());
#endif  // XE_ARCH
    }
  }"""
NEW_A64_FACTORY = """#if XE_ARCH_AMD64
  if (cvars::cpu == "x64") {
    backend.reset(new xe::cpu::backend::x64::X64Backend());
  }
#elif XE_ARCH_ARM64
  if (cvars::cpu == "a64") {
    backend.reset(new xe::cpu::backend::a64::A64Backend());
  }
#endif  // XE_ARCH
  if (cvars::cpu == "any") {
    if (!backend) {
#if XE_ARCH_AMD64
      backend.reset(new xe::cpu::backend::x64::X64Backend());
#elif XE_ARCH_ARM64
      backend.reset(new xe::cpu::backend::a64::A64Backend());
#endif  // XE_ARCH
    }
  }"""

A64_CPU_SOURCES = """if(XE_ARCH_ARM64_VAL)
  file(GLOB XE_CPU_A64_SRCS "${XE_SRC}/xenia/cpu/backend/a64/*.cc")
  list(FILTER XE_CPU_A64_SRCS EXCLUDE REGEX "_win\\.cc$|test")
  list(APPEND XE_CPU_SRCS ${XE_CPU_A64_SRCS})
endif()
"""


def fail(message: str) -> None:
    print(f"Android compatibility patch: ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if not CMAKE.is_file() or not (XENIA / "src").is_dir():
        fail("Xeo/Xenia sources are missing. Run runtime/xeo/setup.sh first.")
    if not APP_MAIN.is_file():
        fail(f"Xeo Android app entry point is missing: {APP_MAIN}")
    if not EMULATOR_SOURCE.is_file():
        fail(f"Xeo emulator implementation is missing: {EMULATOR_SOURCE}")
    # Android's pinned source uses the upstream pthread_t implementation directly.
    cmake_text = CMAKE.read_text(encoding="utf-8")
    changed = False

    if NEW_PATCHER_BLOCK not in cmake_text:
        if cmake_text.count(OLD_PATCHER_BLOCK) != 1:
            fail("Expected optional Xenia patcher source block not found exactly once.")
        cmake_text = cmake_text.replace(OLD_PATCHER_BLOCK, NEW_PATCHER_BLOCK, 1)
        changed = True
    if NEW_APP_BLOCK not in cmake_text:
        if cmake_text.count(OLD_APP_BLOCK) != 1:
            fail("Expected Xenia app source block not found exactly once.")
        cmake_text = cmake_text.replace(OLD_APP_BLOCK, NEW_APP_BLOCK, 1)
        changed = True
    if A64_CPU_SOURCES.strip() not in cmake_text:
        marker = "list(REMOVE_DUPLICATES XE_CPU_SRCS)"
        if cmake_text.count(marker) != 1:
            fail("Expected CPU source-list marker not found exactly once.")
        cmake_text = cmake_text.replace(marker, A64_CPU_SOURCES + marker, 1)
        changed = True
    if changed:
        temp = CMAKE.with_suffix(".cmake.tmp")
        temp.write_text(cmake_text, encoding="utf-8")
        temp.replace(CMAKE)

    app_text = APP_MAIN.read_text(encoding="utf-8")
    app_changed = False
    for old_block, new_block, label in (
        (OLD_HID_INCLUDE, NEW_HID_INCLUDE, "Android HID include"),
        (OLD_HID_OPTIONS, NEW_HID_OPTIONS, "Android HID options"),
        (OLD_HID_FACTORY, NEW_HID_FACTORY, "Android HID driver registration"),
        (OLD_WINDOW_SIZE_DECLS, NEW_WINDOW_SIZE_DEFS, "Android window-size cvar definitions"),
    ):
        if new_block not in app_text:
            if app_text.count(old_block) != 1:
                fail(f"Expected {label} patch anchor not found exactly once.")
            app_text = app_text.replace(old_block, new_block, 1)
            app_changed = True

    if app_changed:
        app_temp = APP_MAIN.with_suffix(".cc.tmp")
        app_temp.write_text(app_text, encoding="utf-8")
        app_temp.replace(APP_MAIN)

    # The pinned Xenia logging API replaced FlushLog with ShutdownLogging.
    if NEW_APP_FLUSH not in app_text:
        if app_text.count(OLD_APP_FLUSH) != 1:
            fail("Expected the obsolete app logging shutdown call exactly once.")
        app_text = app_text.replace(OLD_APP_FLUSH, NEW_APP_FLUSH, 1)
        app_changed = True
    if "xe::FlushLog();" in app_text:
        fail("Obsolete app FlushLog call remains.")
    if app_changed:
        app_temp = APP_MAIN.with_suffix(".cc.tmp")
        app_temp.write_text(app_text, encoding="utf-8")
        app_temp.replace(APP_MAIN)

    if "AndroidInputDriver" not in app_text or 'factory.Add("android"' not in app_text:
        fail("Android gamepad input driver was not registered in the emulator HID factory.")
    if ("DEFINE_int32(window_size_x, 1280" not in app_text
            or "DEFINE_int32(window_size_y, 720" not in app_text
            or "DECLARE_int32(window_size_x);" in app_text
            or "DECLARE_int32(window_size_y);" in app_text):
        fail("Android window-size cvars are not defined in the Xenia app translation unit.")

    if not ANDROID_HID_HEADER.is_file():
        fail(f"Android HID driver header is missing: {ANDROID_HID_HEADER}")
    hid_header_text = ANDROID_HID_HEADER.read_text(encoding="utf-8")
    if NEW_HID_INPUT_TYPE not in hid_header_text:
        if hid_header_text.count(OLD_HID_INPUT_TYPE) != 1:
            fail("Expected Android HID GetKeystroke declaration exactly once.")
        hid_header_text = hid_header_text.replace(OLD_HID_INPUT_TYPE, NEW_HID_INPUT_TYPE, 1)
        hid_temp = ANDROID_HID_HEADER.with_suffix(".h.tmp")
        hid_temp.write_text(hid_header_text, encoding="utf-8")
        hid_temp.replace(ANDROID_HID_HEADER)
    if "InputType GetInputType() const override" not in hid_header_text:
        fail("Android HID driver does not implement InputDriver::GetInputType().")

    emulator_text = EMULATOR_SOURCE.read_text(encoding="utf-8")
    emulator_changed = False
    # Xeo's game-info fallback used KernelState::xconfig, removed by this
    # Xenia pin. Reuse the user_language cvar already used by its XDBF path.
    if NEW_XCONFIG_LANGUAGE not in emulator_text:
        if emulator_text.count(OLD_XCONFIG_LANGUAGE) != 1:
            fail("Expected obsolete game-info xconfig language lookup not found exactly once.")
        emulator_text = emulator_text.replace(OLD_XCONFIG_LANGUAGE, NEW_XCONFIG_LANGUAGE, 1)
        emulator_changed = True
    # Newer reviewed Xenia ARM64 pins already contain A64Backend. Keep support
    # for the older Xeo baseline, but do not re-apply patches already upstream.
    if "xenia/cpu/backend/a64/a64_backend.h" not in emulator_text:
        if emulator_text.count(OLD_A64_INCLUDE) != 1:
            fail("Expected emulator CPU-backend include block not found exactly once.")
        emulator_text = emulator_text.replace(OLD_A64_INCLUDE, NEW_A64_INCLUDE, 1)
        emulator_changed = True
    if "A64Backend" not in emulator_text:
        if emulator_text.count(OLD_A64_FACTORY) != 1:
            fail("Expected emulator CPU-backend factory block not found exactly once.")
        emulator_text = emulator_text.replace(OLD_A64_FACTORY, NEW_A64_FACTORY, 1)
        emulator_changed = True
    if emulator_changed:
        emulator_temp = EMULATOR_SOURCE.with_suffix(".cc.tmp")
        emulator_temp.write_text(emulator_text, encoding="utf-8")
        emulator_temp.replace(EMULATOR_SOURCE)

    if "A64Backend" not in emulator_text or "xenia/cpu/backend/a64/a64_backend.h" not in emulator_text:
        fail("ARM64 PPC JIT backend is not wired into Emulator::Setup.")

    # Xeo's XAM dialog code used a removed boolean. Current Xenia uses a
    # reference-counted active-dialog counter; preserve balanced open/close
    # transitions and drop two stale decrements (one duplicate close callback,
    # one headless callback that never opened a dialog).
    if not XAM_UI_SOURCE.is_file():
        fail(f"XAM UI source is missing: {XAM_UI_SOURCE}")
    xam_ui_text = XAM_UI_SOURCE.read_text(encoding="utf-8")
    if OLD_XAM_DIALOG_OPEN in xam_ui_text:
        if xam_ui_text.count(OLD_XAM_DIALOG_OPEN) != 7:
            fail("Expected seven legacy XAM dialog-open stores.")
        xam_ui_text = xam_ui_text.replace(OLD_XAM_DIALOG_OPEN, NEW_XAM_DIALOG_OPEN)
    if OLD_XAM_DIALOG_CLOSE in xam_ui_text:
        if xam_ui_text.count(OLD_XAM_DIALOG_CLOSE) != 5:
            fail("Expected five legacy XAM dialog-close stores.")
        # The close callback is followed by the dispatch helper's own close;
        # only decrement once. Headless async dispatch is not an XAM dialog.
        duplicate_close = "        kernel_state()->xam_state()->is_xam_dialog_present_.store(false);"
        if xam_ui_text.count(duplicate_close) != 1:
            fail("Expected the duplicate MessageBox close callback exactly once.")
        xam_ui_text = xam_ui_text.replace(duplicate_close, "", 1)
        headless_close = "    kernel_state()->xam_state()->is_xam_dialog_present_.store(false);"
        if xam_ui_text.count(headless_close) != 4:
            fail("Expected dialog async and headless async close stores.")
        # The four-space prefix also matches the two six-space sync closes.
        # Remove only the final occurrence, which belongs to headless dispatch.
        headless_index = xam_ui_text.rfind(headless_close)
        xam_ui_text = xam_ui_text[:headless_index] + xam_ui_text[headless_index + len(headless_close):]
        xam_ui_text = xam_ui_text.replace(OLD_XAM_DIALOG_CLOSE, NEW_XAM_DIALOG_CLOSE)
    if "is_xam_dialog_present_" in xam_ui_text:
        fail("Obsolete XAM dialog boolean remains after migration.")
    if xam_ui_text.count(NEW_XAM_DIALOG_OPEN) != 7:
        fail("XAM dialog open counter migration did not produce seven opens.")
    if xam_ui_text.count(NEW_XAM_DIALOG_CLOSE) != 3:
        fail("XAM dialog close counter migration did not produce three close sites.")
    if "xam_ui_text" in locals():
        xam_ui_temp = XAM_UI_SOURCE.with_suffix(".cc.tmp")
        xam_ui_temp.write_text(xam_ui_text, encoding="utf-8")
        xam_ui_temp.replace(XAM_UI_SOURCE)

    # Xeo's Android window adapter retained a resize enum removed by the
    # current Xenia Window API. Match the pinned upstream three-argument call.
    if not ANDROID_WINDOW_SOURCE.is_file():
        fail(f"Android window source is missing: {ANDROID_WINDOW_SOURCE}")
    android_window_text = ANDROID_WINDOW_SOURCE.read_text(encoding="utf-8")
    if NEW_WINDOW_RESIZE_CALL not in android_window_text:
        if android_window_text.count(OLD_WINDOW_RESIZE_CALL) != 1:
            fail("Expected obsolete Android window resize call exactly once.")
        android_window_text = android_window_text.replace(
            OLD_WINDOW_RESIZE_CALL, NEW_WINDOW_RESIZE_CALL, 1
        )
        android_window_temp = ANDROID_WINDOW_SOURCE.with_suffix(".cc.tmp")
        android_window_temp.write_text(android_window_text, encoding="utf-8")
        android_window_temp.replace(ANDROID_WINDOW_SOURCE)
    if "WindowResizeAction::kManual" in android_window_text:
        fail("Obsolete Android WindowResizeAction reference remains.")

    # Xeo's XAM metadata patch predates the removal of KernelState::xconfig.
    # Audio uses Xenia's current audio_flag cvar; IPTV remains an explicit stub.
    if not XAM_INFO_SOURCE.is_file():
        fail(f"XAM info source is missing: {XAM_INFO_SOURCE}")
    xam_info_text = XAM_INFO_SOURCE.read_text(encoding="utf-8")
    xam_info_changed = False
    if OLD_XAM_XCONFIG_INCLUDE in xam_info_text:
        if xam_info_text.count(OLD_XAM_XCONFIG_INCLUDE) != 1:
            fail("Expected old XAM XConfig include exactly once.")
        xam_info_text = xam_info_text.replace(OLD_XAM_XCONFIG_INCLUDE, "", 1)
        xam_info_changed = True
    if "DECLARE_uint32(audio_flag);" not in xam_info_text:
        if xam_info_text.count(OLD_XAM_INFO_CVAR_MARKER) != 1:
            fail("Expected XAM cvar declaration anchor exactly once.")
        xam_info_text = xam_info_text.replace(
            OLD_XAM_INFO_CVAR_MARKER, NEW_XAM_INFO_CVAR_MARKER, 1
        )
        xam_info_changed = True
    if "DECLARE_int32(user_country);" not in xam_info_text:
        if xam_info_text.count("DECLARE_uint32(audio_flag);") != 1:
            fail("Expected XAM audio cvar declaration anchor exactly once.")
        xam_info_text = xam_info_text.replace(
            "DECLARE_uint32(audio_flag);",
            "DECLARE_uint32(audio_flag);\nDECLARE_int32(user_country);",
            1,
        )
        xam_info_changed = True
    # Xeo's older XAM info patch removed the game-region helper still called
    # by the pinned upstream xam_locale.cc. Restore the current upstream helper
    # and export so both the locale call and guest XGetGameRegion resolve.
    if "uint32_t xeXGetGameRegion()" not in xam_info_text:
        region_anchor = "DECLARE_XAM_EXPORT1(XGetAVPack, kNone, kStub);"
        if xam_info_text.count(region_anchor) != 1:
            fail("Expected XGetAVPack export anchor once before inserting game-region helper.")
        xam_info_text = xam_info_text.replace(
            region_anchor, region_anchor + "\n\n" + GAME_REGION_FUNCTION, 1
        )
        xam_info_changed = True
    if ("uint32_t xeXGetGameRegion()" not in xam_info_text
            or "DECLARE_XAM_EXPORT1(XGetGameRegion, kNone, kStub);" not in xam_info_text):
        fail("XAM game-region helper/export is missing after compatibility patch.")
    if NEW_AUDIO_FLAGS_READ not in xam_info_text:
        if xam_info_text.count(OLD_AUDIO_FLAGS_READ) != 1:
            fail("Expected old XAM audio XConfig lookup exactly once.")
        xam_info_text = xam_info_text.replace(OLD_AUDIO_FLAGS_READ, NEW_AUDIO_FLAGS_READ, 1)
        xam_info_changed = True
    if NEW_IPTV_ENABLED not in xam_info_text:
        if xam_info_text.count(OLD_IPTV_ENABLED) != 1:
            fail("Expected old XAM IPTV configuration function exactly once.")
        xam_info_text = xam_info_text.replace(OLD_IPTV_ENABLED, NEW_IPTV_ENABLED, 1)
        xam_info_changed = True
    if NEW_IPTV_NAME_FUNCTION not in xam_info_text:
        if xam_info_text.count(OLD_IPTV_NAME_FUNCTION) != 1:
            fail("Expected old XAM IPTV service-name function exactly once.")
        xam_info_text = xam_info_text.replace(
            OLD_IPTV_NAME_FUNCTION, NEW_IPTV_NAME_FUNCTION, 1
        )
        xam_info_changed = True
    if ("kernel_state()->xconfig()" in xam_info_text
            or "xenia/kernel/xconfig.h" in xam_info_text
            or "GetIptvNameAddress()" in xam_info_text):
        fail("Obsolete kernel XConfig/IPTV APIs remain in XAM info source.")
    # The old Xeo patch used FlushLog, removed upstream. ShutdownLogging queues
    # the logger terminator, waits for the writer thread, and flushes file sinks
    # during sink destruction before the process exits.
    if "xe::FlushLog();" in xam_info_text:
        if xam_info_text.count("xe::FlushLog();") != 2:
            fail("Expected the two obsolete XAM log flush calls exactly once each.")
        xam_info_text = xam_info_text.replace(
            "xe::FlushLog();", "xe::ShutdownLogging();"
        )
        xam_info_changed = True
    if "xe::FlushLog();" in xam_info_text:
        fail("Obsolete XAM FlushLog call remains.")
    if xam_info_changed:
        xam_info_temp = XAM_INFO_SOURCE.with_suffix(".cc.tmp")
        xam_info_temp.write_text(xam_info_text, encoding="utf-8")
        xam_info_temp.replace(XAM_INFO_SOURCE)

    if "DECLARE_int32(user_country);" not in xam_info_text:
        fail("XAM game-region cvar declaration is missing.")
    # Expose Xenia's existing Vulkan FidelityFX FSR/CAS output scaler to the
    # Android activity. The setter is called from the UI thread as required by
    # Presenter::SetGuestOutputPaintConfigFromUIThread.
    if not JNI_SOURCE.is_file():
        fail(f"Xeo Android JNI bridge is missing: {JNI_SOURCE}")
    jni_text = JNI_SOURCE.read_text(encoding="utf-8")
    for include in (
            '#include "xenia/gpu/graphics_system.h"',
            '#include "xenia/ui/presenter.h"'):
        if include not in jni_text:
            include_anchor = '#include "xenia/emulator.h"'
            if jni_text.count(include_anchor) != 1:
                fail("Expected Xeo JNI emulator include anchor exactly once.")
            jni_text = jni_text.replace(include_anchor,
                                        include_anchor + "\n" + include, 1)
    if SCALING_JNI_FUNCTION.strip() not in jni_text:
        extern_close = "}  // extern \"C\""
        if jni_text.count(extern_close) != 1:
            fail("Expected one JNI extern-C closing anchor.")
        jni_text = jni_text.replace(
            extern_close, SCALING_JNI_FUNCTION + "\n" + extern_close, 1)
    if ("nativeSetDisplayScaling" not in jni_text
            or "SetGuestOutputPaintConfigFromUIThread(config)" not in jni_text):
        fail("FidelityFX output scaling JNI bridge was not installed.")
    jni_temp = JNI_SOURCE.with_suffix(".cc.tmp")
    jni_temp.write_text(jni_text, encoding="utf-8")
    jni_temp.replace(JNI_SOURCE)

    print("Android compatibility patch: PASS (HID, ARM64 PPC JIT, game-region helper, window cvars, current XAM config API and optional app files).")


if __name__ == "__main__":
    main()
