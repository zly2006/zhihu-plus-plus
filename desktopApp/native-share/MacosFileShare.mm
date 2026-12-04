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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#import <AppKit/AppKit.h>
#import <dispatch/dispatch.h>
#include <jni.h>
#include <cmath>
#include <algorithm>

@interface ZhihuFileShare : NSObject <NSSharingServicePickerDelegate>
@property(nonatomic, strong) NSSharingServicePicker *picker;
@property(nonatomic, strong) dispatch_semaphore_t completion;
@property(nonatomic) BOOL selected;
@end

// AppKit 的 delegate 是弱引用；只在系统选择面板存在期间保留它。
static ZhihuFileShare *activeSharing;

@implementation ZhihuFileShare
- (void)sharingServicePicker:(NSSharingServicePicker *)picker didChooseSharingService:(NSSharingService *)service {
    self.selected = service != nil;
    dispatch_semaphore_signal(self.completion);
    dispatch_async(dispatch_get_main_queue(), ^{
        if (activeSharing == self) activeSharing = nil;
        self.picker.delegate = nil;
        self.picker = nil;
    });
}
@end

static NSString *fromJava(JNIEnv *env, jstring value) {
    if (!value) return nil;
    const jchar *characters = env->GetStringChars(value, nullptr);
    if (!characters) return nil;
    NSString *result = [[NSString alloc] initWithCharacters:reinterpret_cast<const unichar *>(characters)
                                                    length:env->GetStringLength(value)];
    env->ReleaseStringChars(value, characters);
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_github_zly2006_zhihu_desktop_DesktopFileShareBridge_shareContent(
    JNIEnv *env, jobject, jobject, jstring payload, jstring, jboolean isFile, jobject cancelled) {
    @autoreleasepool {
        jclass flagClass = env->GetObjectClass(cancelled);
        if (!flagClass) return JNI_FALSE;
        jmethodID getCancelled = env->GetMethodID(flagClass, "get", "()Z");
        env->DeleteLocalRef(flagClass);
        if (!getCancelled || env->CallBooleanMethod(cancelled, getCancelled) == JNI_TRUE || env->ExceptionCheck()) return JNI_FALSE;
        NSString *value = fromJava(env, payload);
        if (env->ExceptionCheck()) return JNI_FALSE;
        if (NSThread.isMainThread) {
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "System sharing must be requested from a background worker.");
            return JNI_FALSE;
        }
        __block NSString *failure = nil;
        __block ZhihuFileShare *request = nil;
        void (^show)(void) = ^{
            @try {
                if (activeSharing) {
                    failure = @"Close the current sharing panel and try again.";
                    return;
                }
                NSWindow *window = NSApp.keyWindow ?: NSApp.mainWindow;
                NSView *view = window.contentView;
                if (!view || !window.visible || !value.length) {
                    failure = @"The content or application window is unavailable.";
                    return;
                }
                id item = value;
                if (isFile == JNI_TRUE) {
                    BOOL isDirectory = NO;
                    if (!value.isAbsolutePath || ![NSFileManager.defaultManager fileExistsAtPath:value isDirectory:&isDirectory] || isDirectory) {
                        failure = @"The shared file is unavailable.";
                        return;
                    }
                    item = [NSURL fileURLWithPath:value isDirectory:NO];
                }
                activeSharing = [ZhihuFileShare new];
                request = activeSharing;
                request.completion = dispatch_semaphore_create(0);
                activeSharing.picker = [[NSSharingServicePicker alloc] initWithItems:@[item]];
                activeSharing.picker.delegate = activeSharing;
                [activeSharing.picker showRelativeToRect:NSMakeRect(NSMidX(view.bounds), NSMidY(view.bounds), 1, 1)
                                                 ofView:view preferredEdge:NSMinYEdge];
            } @catch (NSException *exception) {
                activeSharing = nil;
                failure = exception.reason ?: @"System file sharing failed.";
            }
        };
        dispatch_sync(dispatch_get_main_queue(), show);
        if (failure) {
            env->ThrowNew(env->FindClass("java/io/IOException"), failure.UTF8String);
            return JNI_FALSE;
        }
        while (dispatch_semaphore_wait(request.completion, dispatch_time(DISPATCH_TIME_NOW, 50 * NSEC_PER_MSEC)) != 0) {
            if (env->CallBooleanMethod(cancelled, getCancelled) == JNI_TRUE || env->ExceptionCheck()) {
                // 不撤销已开始的接收方操作；尚在选择时让系统面板继续管理自身生命周期。
                return JNI_FALSE;
            }
        }
        return request.selected ? JNI_TRUE : JNI_FALSE;
    }
}

@interface ZhihuAccentObservation : NSObject
@property(nonatomic) JavaVM *vm;
@property(nonatomic) jobject callback;
@property(nonatomic) jmethodID accept;
@property(nonatomic, strong) id observer;
- (void)publish;
@end

@implementation ZhihuAccentObservation
- (void)publish {
    if (!self.callback) return;
    jint argb = 0;
    @try {
        NSColor *color = [NSColor.controlAccentColor colorUsingColorSpace:NSColorSpace.sRGBColorSpace];
        if (color) {
            const auto channel = [](CGFloat value) -> unsigned { return std::lround(std::clamp(value, CGFloat(0), CGFloat(1)) * 255); };
            argb = static_cast<jint>((channel(color.alphaComponent) << 24) | (channel(color.redComponent) << 16) |
                (channel(color.greenComponent) << 8) | channel(color.blueComponent));
        }
    } @catch (NSException *exception) { }
    JNIEnv *env = nullptr;
    JavaVM *vm = self.vm;
    const bool attach = vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) == JNI_EDETACHED;
    if (attach && vm->AttachCurrentThreadAsDaemon(reinterpret_cast<void **>(&env), nullptr) != JNI_OK) return;
    if (!env) return;
    env->CallVoidMethod(self.callback, self.accept, argb);
    if (env->ExceptionCheck()) env->ExceptionClear();
    if (attach) vm->DetachCurrentThread();
}
@end

extern "C" JNIEXPORT jlong JNICALL
Java_com_github_zly2006_zhihu_desktop_DesktopFileShareBridge_startAccentColorObservation(
    JNIEnv *env, jobject, jobject listener) {
    @autoreleasepool {
        JavaVM *vm = nullptr;
        if (env->GetJavaVM(&vm) != JNI_OK) return 0;
        jclass type = env->GetObjectClass(listener);
        if (!type) return 0;
        jmethodID accept = env->GetMethodID(type, "accept", "(I)V");
        env->DeleteLocalRef(type);
        if (!accept) return 0;
        jobject callback = env->NewGlobalRef(listener);
        if (!callback) return 0;
        ZhihuAccentObservation *observation = [ZhihuAccentObservation new];
        observation.vm = vm;
        observation.accept = accept;
        observation.callback = callback;
        void (^start)(void) = ^{
            @try {
                __weak ZhihuAccentObservation *weakObservation = observation;
                observation.observer = [NSNotificationCenter.defaultCenter addObserverForName:NSSystemColorsDidChangeNotification
                    object:nil queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *) { [weakObservation publish]; }];
                [observation publish];
            } @catch (NSException *exception) { }
        };
        if (NSThread.isMainThread) start();
        else dispatch_sync(dispatch_get_main_queue(), start);
        if (!observation.observer) {
            env->DeleteGlobalRef(callback);
            observation.callback = nullptr;
            return 0;
        }
        return reinterpret_cast<jlong>((__bridge_retained void *)observation);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_github_zly2006_zhihu_desktop_DesktopFileShareBridge_stopAccentColorObservation(
    JNIEnv *env, jobject, jlong handle) {
    @autoreleasepool {
        ZhihuAccentObservation *observation = (__bridge_transfer ZhihuAccentObservation *)(reinterpret_cast<void *>(handle));
        if (!observation) return;
        jobject callback = observation.callback;
        void (^stop)(void) = ^{
            // 与系统通知在主队列串行；取消后已排队的回调不得再访问 Java 引用。
            observation.callback = nullptr;
            [NSNotificationCenter.defaultCenter removeObserver:observation.observer];
            observation.observer = nil;
        };
        if (NSThread.isMainThread) stop();
        else dispatch_sync(dispatch_get_main_queue(), stop);
        env->DeleteGlobalRef(callback);
    }
}
