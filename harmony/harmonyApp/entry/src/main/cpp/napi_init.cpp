#include "libkn_api.h"
#include "napi/native_api.h"
#include "hilog/log.h"
#include <atomic>
#include <mutex>
#include <string>

#ifndef LOG_DOMAIN
#define LOG_DOMAIN 0x0000
#endif

namespace {

struct HostEventPayload {
    std::string action;
    std::string payloadJson;
};

std::mutex g_tsfnMutex;
napi_threadsafe_function g_hostEventTsfn = nullptr;

std::string ReadStringArg(napi_env env, napi_value value, size_t maxLen = 8 * 1024 * 1024) {
    if (value == nullptr) {
        return {};
    }
    napi_valuetype type = napi_undefined;
    if (napi_typeof(env, value, &type) != napi_ok || type != napi_string) {
        return {};
    }
    size_t length = 0;
    if (napi_get_value_string_utf8(env, value, nullptr, 0, &length) != napi_ok || length > maxLen) {
        return {};
    }
    std::string out(length + 1, '\0');
    if (napi_get_value_string_utf8(env, value, &out[0], out.size(), &length) != napi_ok) {
        return {};
    }
    out.resize(length);
    return out;
}

bool ReadBoolArg(napi_env env, napi_value value, bool fallback = false) {
    bool result = fallback;
    if (value != nullptr && napi_get_value_bool(env, value, &result) == napi_ok) {
        return result;
    }
    return fallback;
}

int32_t ReadInt32Arg(napi_env env, napi_value value, int32_t fallback = 0) {
    int32_t result = fallback;
    if (value != nullptr && napi_get_value_int32(env, value, &result) == napi_ok) {
        return result;
    }
    return fallback;
}

void CallJsHostEvent(napi_env env, napi_value jsCallback, void* /*context*/, void* data) {
    auto* event = static_cast<HostEventPayload*>(data);
    if (event == nullptr) {
        return;
    }
    if (env != nullptr && jsCallback != nullptr) {
        napi_value argv[2] = {nullptr, nullptr};
        napi_create_string_utf8(env, event->action.c_str(), event->action.size(), &argv[0]);
        napi_create_string_utf8(env, event->payloadJson.c_str(), event->payloadJson.size(), &argv[1]);
        napi_value undefined = nullptr;
        napi_get_undefined(env, &undefined);
        napi_call_function(env, undefined, jsCallback, 2, argv, nullptr);
    }
    delete event;
}

// 由 Kotlin/Native 任意线程回调，通过 napi_threadsafe_function 安全投递回 ArkTS UI 线程。
void ForwardKotlinHostEvent(const char* action, const char* payloadJson) {
    napi_threadsafe_function tsfn = nullptr;
    {
        std::lock_guard<std::mutex> lock(g_tsfnMutex);
        tsfn = g_hostEventTsfn;
    }
    if (tsfn == nullptr) {
        return;
    }
    auto* event = new HostEventPayload{
        action != nullptr ? std::string(action) : std::string(),
        payloadJson != nullptr ? std::string(payloadJson) : std::string("{}")
    };
    if (napi_call_threadsafe_function(tsfn, event, napi_tsfn_nonblocking) != napi_ok) {
        delete event;
    }
}

napi_value NapiMainArkUIViewController(napi_env env, napi_callback_info /*info*/) {
    return reinterpret_cast<napi_value>(MainArkUIViewController(env));
}

napi_value NapiRegisterHostEventHandler(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    if (napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr) != napi_ok || argc < 1) {
        return nullptr;
    }
    napi_valuetype type = napi_undefined;
    if (napi_typeof(env, argv[0], &type) != napi_ok || type != napi_function) {
        return nullptr;
    }

    napi_value resourceName = nullptr;
    napi_create_string_utf8(env, "ZhihuOhosHostEventDispatcher", NAPI_AUTO_LENGTH, &resourceName);

    napi_threadsafe_function newTsfn = nullptr;
    if (napi_create_threadsafe_function(
            env,
            argv[0],
            nullptr,
            resourceName,
            0,
            1,
            nullptr,
            nullptr,
            nullptr,
            CallJsHostEvent,
            &newTsfn) != napi_ok) {
        return nullptr;
    }

    napi_threadsafe_function oldTsfn = nullptr;
    {
        std::lock_guard<std::mutex> lock(g_tsfnMutex);
        oldTsfn = g_hostEventTsfn;
        g_hostEventTsfn = newTsfn;
    }
    OhosSetNativeEventCallback(reinterpret_cast<void*>(&ForwardKotlinHostEvent));
    if (oldTsfn != nullptr) {
        napi_release_threadsafe_function(oldTsfn, napi_tsfn_release);
    }
    return nullptr;
}

napi_value NapiInitHostEnvironment(napi_env env, napi_callback_info info) {
    size_t argc = 5;
    napi_value argv[5] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    const std::string dataDir = argc > 0 ? ReadStringArg(env, argv[0]) : "";
    const std::string resDir = argc > 1 ? ReadStringArg(env, argv[1]) : "";
    const std::string version = argc > 2 ? ReadStringArg(env, argv[2]) : "";
    const int32_t apiVersion = argc > 3 ? ReadInt32Arg(env, argv[3], 0) : 0;
    const std::string support = argc > 4 ? ReadStringArg(env, argv[4]) : "unknown";
    OhosInitHostEnvironment(
        const_cast<char*>(dataDir.c_str()),
        const_cast<char*>(resDir.c_str()),
        const_cast<char*>(version.c_str()),
        apiVersion,
        const_cast<char*>(support.c_str()));
    return nullptr;
}

napi_value NapiSetDarkTheme(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    OhosSetDarkTheme(argc > 0 && ReadBoolArg(env, argv[0], false));
    return nullptr;
}

napi_value NapiSetGripState(napi_env env, napi_callback_info info) {
    size_t argc = 2;
    napi_value argv[2] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    OhosSetGripState(
        argc > 0 && ReadBoolArg(env, argv[0], false),
        argc > 1 && ReadBoolArg(env, argv[1], false));
    return nullptr;
}

napi_value NapiSetNativeHdsBottomBar(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    OhosSetNativeHdsBottomBar(argc > 0 && ReadBoolArg(env, argv[0], false));
    return nullptr;
}

napi_value NapiSetImmersiveMaterialMode(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    const std::string mode = argc > 0 ? ReadStringArg(env, argv[0]) : "adaptive";
    OhosSetImmersiveMaterialMode(const_cast<char*>(mode.c_str()));
    return nullptr;
}

napi_value NapiSetArkUIGlassProbe(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    OhosSetArkUIGlassProbe(argc > 0 && ReadBoolArg(env, argv[0], false));
    return nullptr;
}

napi_value NapiSelectMainTab(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    if (argc > 0) {
        OhosSelectMainTab(ReadInt32Arg(env, argv[0], 0));
    }
    return nullptr;
}

napi_value NapiHandleDeepLink(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    if (argc > 0) {
        const std::string url = ReadStringArg(env, argv[0]);
        if (!url.empty()) {
            OhosHandleDeepLink(const_cast<char*>(url.c_str()));
        }
    }
    return nullptr;
}

napi_value NapiHandleBackPress(napi_env env, napi_callback_info /*info*/) {
    napi_value result = nullptr;
    napi_get_boolean(env, OhosHandleBackPress(), &result);
    return result;
}

napi_value NapiDeliverPickedFile(napi_env env, napi_callback_info info) {
    size_t argc = 3;
    napi_value argv[3] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    const int32_t requestId = argc > 0 ? ReadInt32Arg(env, argv[0], 0) : 0;
    const std::string fileName = argc > 1 ? ReadStringArg(env, argv[1]) : "";
    const std::string sandboxPath = argc > 2 ? ReadStringArg(env, argv[2]) : "";
    OhosDeliverPickedFile(
        requestId,
        const_cast<char*>(fileName.c_str()),
        const_cast<char*>(sandboxPath.c_str()));
    return nullptr;
}

napi_value NapiDeliverQrScanResult(napi_env env, napi_callback_info info) {
    size_t argc = 2;
    napi_value argv[2] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    const int32_t requestId = argc > 0 ? ReadInt32Arg(env, argv[0], 0) : 0;
    const std::string content = argc > 1 ? ReadStringArg(env, argv[1]) : "";
    OhosDeliverQrScanResult(requestId, const_cast<char*>(content.c_str()));
    return nullptr;
}

napi_value NapiUpdateTtsState(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argv[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, argv, nullptr, nullptr);
    if (argc > 0) {
        OhosUpdateTtsState(ReadInt32Arg(env, argv[0], 0));
    }
    return nullptr;
}

}  // namespace

EXTERN_C_START
static napi_value Init(napi_env env, napi_value exports) {
    androidx_compose_ui_arkui_init(env, exports);
    napi_property_descriptor desc[] = {
        {"MainArkUIViewController", nullptr, NapiMainArkUIViewController, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"registerHostEventHandler", nullptr, NapiRegisterHostEventHandler, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"initHostEnvironment", nullptr, NapiInitHostEnvironment, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"setDarkTheme", nullptr, NapiSetDarkTheme, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"setGripState", nullptr, NapiSetGripState, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"setNativeHdsBottomBar", nullptr, NapiSetNativeHdsBottomBar, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"setImmersiveMaterialMode", nullptr, NapiSetImmersiveMaterialMode, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"setArkUIGlassProbe", nullptr, NapiSetArkUIGlassProbe, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"selectMainTab", nullptr, NapiSelectMainTab, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"handleDeepLink", nullptr, NapiHandleDeepLink, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"handleBackPress", nullptr, NapiHandleBackPress, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"deliverPickedFile", nullptr, NapiDeliverPickedFile, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"deliverQrScanResult", nullptr, NapiDeliverQrScanResult, nullptr, nullptr, nullptr, napi_default, nullptr},
        {"updateTtsState", nullptr, NapiUpdateTtsState, nullptr, nullptr, nullptr, napi_default, nullptr},
    };
    napi_define_properties(env, exports, sizeof(desc) / sizeof(desc[0]), desc);
    return exports;
}
EXTERN_C_END

static napi_module entryModule = {
    .nm_version = 1,
    .nm_flags = 0,
    .nm_filename = nullptr,
    .nm_register_func = Init,
    .nm_modname = "entry",
    .nm_priv = nullptr,
    .reserved = { 0 },
};

extern "C" __attribute__((constructor)) void RegisterEntryModule(void) {
    napi_module_register(&entryModule);
}
