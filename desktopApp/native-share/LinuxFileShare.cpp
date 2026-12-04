/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

#include <algorithm>
#include <cstdint>
#include <map>
#include <memory>
#include <optional>
#include <stdexcept>
#include <string>

namespace delivery {
/** One deadline covers connecting, querying capabilities, composing and waiting for the response. */
struct Deadline {
    enum class Stop { None, Cancelled, TimedOut };
    std::int64_t expiresAt;
    Stop reason = Stop::None;
    bool cleanup = false;

    bool poll(std::int64_t now, bool cancelled) {
        if (cleanup) return now >= expiresAt;
        if (reason == Stop::None) {
            if (cancelled) reason = Stop::Cancelled;
            else if (now >= expiresAt) reason = Stop::TimedOut;
        }
        return reason != Stop::None;
    }

    void beginCleanup(std::int64_t now) {
        if (cleanup) return;
        cleanup = true;
        // Best-effort Request.Close and disconnect never add another 25-second wait.
        expiresAt = std::min(expiresAt, now + 250000);
    }
};

/** Only the pinned portal owner and this private connection's request subtree can enter the mailbox. */
struct Responses {
    std::string owner;
    std::string prefix;
    std::map<std::string, std::uint32_t> values;
    bool overflow = false;

    bool ownsPath(const std::string& path) const {
        if (path.compare(0, prefix.size(), prefix) != 0) return false;
        const auto token = path.substr(prefix.size());
        return !token.empty() && token.size() <= 256 && std::all_of(token.begin(), token.end(), [](char c) {
            return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
        });
    }

    bool accept(const std::string& sender, const std::string& path, std::uint32_t result) {
        if (sender != owner || !ownsPath(path) || result > 2) return false;
        if (values.find(path) != values.end()) return false;
        if (values.size() >= 16) { overflow = true; return false; }
        values.emplace(path, result);
        return true;
    }

    std::optional<std::uint32_t> forHandle(const std::string& handle) const {
        auto found = values.find(handle);
        return found == values.end() ? std::nullopt : std::optional<std::uint32_t>(found->second);
    }
};
}

#include <jni.h>
#include <gio/gio.h>
#include <gio/gunixfdlist.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <cstring>

namespace {
constexpr const char* portal = "org.freedesktop.portal.Desktop";
constexpr const char* portalPath = "/org/freedesktop/portal/desktop";
constexpr const char* requestInterface = "org.freedesktop.portal.Request";
constexpr gint methodTimeoutMs = 25000;

template<class T> struct ObjectUnref { void operator()(T* value) const { if (value) g_object_unref(value); } };
template<class T> using Object = std::unique_ptr<T, ObjectUnref<T>>;
struct VariantUnref { void operator()(GVariant* value) const { if (value) g_variant_unref(value); } };
using Variant = std::unique_ptr<GVariant, VariantUnref>;
struct Free { void operator()(void* value) const { g_free(value); } };
using Text = std::unique_ptr<gchar, Free>;
struct Descriptor { int value = -1; ~Descriptor() { if (value >= 0) close(value); } };
struct Error {
    GError* value = nullptr;
    ~Error() { if (value) g_error_free(value); }
    operator GError**() { return &value; }
};

void require(bool value) { if (!value) throw std::runtime_error("Desktop delivery failed"); }
struct Stopped {};

std::string utf8(JNIEnv* env, jstring input) {
    require(input != nullptr);
    const jsize length = env->GetStringLength(input);
    require(length > 0 && length <= 1024 * 1024);
    const auto* characters = env->GetStringChars(input, nullptr);
    require(characters != nullptr);
    Error error;
    glong bytes = 0;
    Text converted(g_utf16_to_utf8(reinterpret_cast<const gunichar2*>(characters), length, nullptr, &bytes, error));
    env->ReleaseStringChars(input, characters);
    require(converted != nullptr && std::memchr(converted.get(), 0, bytes) == nullptr);
    return std::string(converted.get(), bytes);
}

struct Pending {
    Object<GAsyncResult> result;
    static void completed(GObject*, GAsyncResult* result, gpointer data) {
        static_cast<Pending*>(data)->result.reset(G_ASYNC_RESULT(g_object_ref(result)));
    }
};

/** The JNI worker pumps its own context; no additional polling thread or process-global main loop. */
class Operation {
    JNIEnv* env;
    jobject flag;
    jmethodID get;
    GMainContext* context = g_main_context_new();
    Object<GCancellable> cancellable{g_cancellable_new()};
    delivery::Deadline deadline{g_get_monotonic_time() + 5 * 60 * G_TIME_SPAN_SECOND};

    bool poll() {
        const bool stop = deadline.poll(g_get_monotonic_time(), !deadline.cleanup &&
            (env->ExceptionCheck() || env->CallBooleanMethod(flag, get)));
        if (stop) g_cancellable_cancel(cancellable.get());
        return stop;
    }

    void wait(Pending& pending) {
        // Cancellation completes the GIO callback promptly; always finish it before destroying callback data.
        while (!pending.result) pump();
        poll();
    }

public:
    Operation(JNIEnv* env, jobject flag, jmethodID get) : env(env), flag(flag), get(get) {
        g_main_context_push_thread_default(context);
    }
    ~Operation() {
        g_main_context_pop_thread_default(context);
        g_main_context_unref(context);
    }

    void checkActive() { if (poll()) throw Stopped{}; }
    bool wasCancelled() const { return deadline.reason == delivery::Deadline::Stop::Cancelled; }

    void pump() {
        poll();
        for (int i = 0; i < 16 && g_main_context_iteration(context, false); i++) {}
        g_usleep(1000);
    }

    void beginCleanup() {
        if (deadline.cleanup) return;
        deadline.beginCleanup(g_get_monotonic_time());
        g_cancellable_reset(cancellable.get());
    }

    Object<GDBusConnection> connect(const char* address) {
        checkActive();
        Pending pending;
        g_dbus_connection_new_for_address(address,
            static_cast<GDBusConnectionFlags>(G_DBUS_CONNECTION_FLAGS_AUTHENTICATION_CLIENT | G_DBUS_CONNECTION_FLAGS_MESSAGE_BUS_CONNECTION),
            nullptr, cancellable.get(), Pending::completed, &pending);
        wait(pending);
        Error error;
        Object<GDBusConnection> connection(g_dbus_connection_new_for_address_finish(pending.result.get(), error));
        if (!connection) { checkActive(); require(false); }
        g_dbus_connection_set_exit_on_close(connection.get(), false);
        return connection;
    }

    Variant call(GDBusConnection* connection, const char* owner, const char* path, const char* interface,
            const char* method, GVariant* arguments, const GVariantType* reply, GUnixFDList* descriptors = nullptr) {
        // Sink before checking cancellation, including for callers passing a newly constructed floating variant.
        Variant ownedArguments(arguments ? g_variant_ref_sink(arguments) : nullptr);
        checkActive();
        const gint timeout = static_cast<gint>(std::max<std::int64_t>(1,
            std::min<std::int64_t>(methodTimeoutMs, (deadline.expiresAt - g_get_monotonic_time()) / 1000)));
        Pending pending;
        g_dbus_connection_call_with_unix_fd_list(connection, owner, path, interface, method, ownedArguments.get(), reply,
            G_DBUS_CALL_FLAGS_NONE, timeout, descriptors, cancellable.get(), Pending::completed, &pending);
        wait(pending);
        Error error;
        Variant result(g_dbus_connection_call_with_unix_fd_list_finish(connection, nullptr, pending.result.get(), error));
        checkActive();
        require(result != nullptr);
        return result;
    }

    void disconnect(GDBusConnection* connection) {
        beginCleanup();
        poll();
        Pending pending;
        g_dbus_connection_close(connection, cancellable.get(), Pending::completed, &pending);
        wait(pending);
        Error error;
        g_dbus_connection_close_finish(connection, pending.result.get(), error);
    }
};

void responseReceived(GDBusConnection*, const gchar* sender, const gchar* path, const gchar*, const gchar*, GVariant* parameters, gpointer data) {
    auto* responses = static_cast<delivery::Responses*>(data);
    if (!sender || !path || !g_variant_is_of_type(parameters, G_VARIANT_TYPE("(ua{sv})"))) return;
    guint32 result = 2;
    GVariant* values = nullptr;
    g_variant_get(parameters, "(u@a{sv})", &result, &values);
    g_variant_unref(values);
    try { responses->accept(sender, path, result); } catch (...) { responses->overflow = true; }
}

std::string portalOwner(Operation& operation, GDBusConnection* connection) {
    Variant version = operation.call(connection, portal, portalPath, "org.freedesktop.DBus.Properties", "Get",
        g_variant_new("(ss)", "org.freedesktop.portal.Email", "version"), G_VARIANT_TYPE("(v)"));
    GVariant* boxed = nullptr;
    g_variant_get(version.get(), "(@v)", &boxed);
    Variant box(boxed);
    Variant number(g_variant_get_variant(box.get()));
    require(g_variant_is_of_type(number.get(), G_VARIANT_TYPE_UINT32) && g_variant_get_uint32(number.get()) >= 1);
    Variant owner = operation.call(connection, "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "GetNameOwner",
        g_variant_new("(s)", portal), G_VARIANT_TYPE("(s)"));
    const gchar* name = nullptr;
    g_variant_get(owner.get(), "(&s)", &name);
    require(name && name[0] == ':');
    return name;
}

int composeEmail(Operation& operation, GDBusConnection* connection, const std::string& payload, const std::string& title, bool isFile) {
    if (isFile) require((g_dbus_connection_get_capabilities(connection) & G_DBUS_CAPABILITY_FLAGS_UNIX_FD_PASSING) != 0);
    const auto owner = portalOwner(operation, connection);
    const char* unique = g_dbus_connection_get_unique_name(connection);
    require(unique && unique[0] == ':');
    std::string sender(unique + 1);
    for (char& c : sender) if (c == '.') c = '_';
    Text uuid(g_uuid_string_random());
    std::string token = "zhihu_" + std::string(uuid.get());
    for (char& c : token) if (c == '-') c = '_';
    const std::string prefix = std::string(portalPath) + "/request/" + sender + "/";
    std::string handle = prefix + token;
    GVariantBuilder options;
    g_variant_builder_init(&options, G_VARIANT_TYPE_VARDICT);
    g_variant_builder_add(&options, "{sv}", "handle_token", g_variant_new_string(token.c_str()));
    g_variant_builder_add(&options, "{sv}", "subject", g_variant_new_string(title.c_str()));
    Object<GUnixFDList> descriptors;
    if (isFile) {
        Descriptor file{open(payload.c_str(), O_RDONLY | O_CLOEXEC | O_NOFOLLOW)};
        struct stat stat{};
        require(file.value >= 0 && fstat(file.value, &stat) == 0 && S_ISREG(stat.st_mode) && stat.st_uid == getuid());
        descriptors.reset(g_unix_fd_list_new());
        Error error;
        int index = g_unix_fd_list_append(descriptors.get(), file.value, error);
        require(index >= 0);
        GVariantBuilder attachments;
        g_variant_builder_init(&attachments, G_VARIANT_TYPE("ah"));
        g_variant_builder_add(&attachments, "h", index);
        g_variant_builder_add(&options, "{sv}", "attachment_fds", g_variant_builder_end(&attachments));
    } else {
        g_variant_builder_add(&options, "{sv}", "body", g_variant_new_string(payload.c_str()));
    }
    Variant arguments(g_variant_ref_sink(g_variant_new("(s@a{sv})", "", g_variant_builder_end(&options))));
    delivery::Responses responses{owner, prefix, {}, false};
    // Subscribe before ComposeEmail. GDBus has no object-path-namespace parameter, so the callback
    // rejects every path outside this connection's subtree before storing an early Response.
    guint subscription = g_dbus_connection_signal_subscribe(connection, owner.c_str(), requestInterface, "Response", nullptr, nullptr,
        G_DBUS_SIGNAL_FLAGS_NONE, responseReceived, &responses, nullptr);
    require(subscription != 0);
    bool requestOpen = false;
    try {
        operation.checkActive();
        requestOpen = true;
        Variant result = operation.call(connection, owner.c_str(), portalPath, "org.freedesktop.portal.Email", "ComposeEmail",
            arguments.get(), G_VARIANT_TYPE("(o)"), descriptors.get());
        const gchar* returned = nullptr;
        g_variant_get(result.get(), "(&o)", &returned);
        require(returned && responses.ownsPath(returned));
        handle = returned;
        auto response = responses.forHandle(handle);
        while (!response) {
            operation.checkActive();
            require(!responses.overflow && !g_dbus_connection_is_closed(connection));
            operation.pump();
            response = responses.forHandle(handle);
        }
        requestOpen = false;
        operation.checkActive();
        g_dbus_connection_signal_unsubscribe(connection, subscription);
        subscription = 0;
        if (*response == 1) return 0;
        require(*response == 0);
        // The portal accepted a compose request; it does not report that the user sent the email.
        return 1;
    } catch (...) {
        if (requestOpen) {
            operation.beginCleanup();
            try {
                operation.call(connection, owner.c_str(), handle.c_str(), requestInterface, "Close", nullptr, G_VARIANT_TYPE_UNIT);
            } catch (...) { /* The private connection is disconnected below even if Request.Close fails. */ }
        }
        if (subscription != 0) g_dbus_connection_signal_unsubscribe(connection, subscription);
        throw;
    }
}

int revealFile(Operation& operation, GDBusConnection* connection, const std::string& path) {
    Error error;
    Text uri(g_filename_to_uri(path.c_str(), nullptr, error));
    require(uri != nullptr);
    const gchar* uris[] = {uri.get(), nullptr};
    operation.call(connection, "org.freedesktop.FileManager1", "/org/freedesktop/FileManager1", "org.freedesktop.FileManager1", "ShowItems",
        g_variant_new("(^ass)", uris, ""), G_VARIANT_TYPE_UNIT);
    return 2;
}
}

extern "C" JNIEXPORT jint JNICALL Java_com_github_zly2006_zhihu_desktop_LinuxDesktopDelivery_deliverNative(
        JNIEnv* env, jobject, jstring payloadValue, jstring titleValue, jboolean isFile, jint action, jobject flag) {
    int result = -1;
    try {
        const auto payload = utf8(env, payloadValue);
        const auto title = utf8(env, titleValue);
        const auto flagClass = env->GetObjectClass(flag);
        const auto get = env->GetMethodID(flagClass, "get", "()Z");
        env->DeleteLocalRef(flagClass);
        require(get != nullptr && (action == 1 || action == 2) && (action != 2 || isFile));
        if (isFile) require(!payload.empty() && payload[0] == '/');
        Operation operation(env, flag, get);
        Object<GDBusConnection> connection;
        try {
            const char* address = g_getenv("DBUS_SESSION_BUS_ADDRESS");
            require(address != nullptr && g_str_has_prefix(address, "unix:") && !std::strchr(address, ';'));
            connection = operation.connect(address);
            result = action == 1 ? composeEmail(operation, connection.get(), payload, title, isFile) : revealFile(operation, connection.get(), payload);
        } catch (const Stopped&) {
            result = operation.wasCancelled() ? 0 : -1;
        } catch (...) {
            result = -1;
        }
        if (connection) operation.disconnect(connection.get());
    } catch (...) {
        // Kotlin displays localized, action-specific errors; never expose an attachment path in a native exception.
        result = -1;
    }
    return result;
}
