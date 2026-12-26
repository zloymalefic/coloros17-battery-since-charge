// Loads the embedded DEX into the Battery UI process and nowhere else.
#include <android/log.h>
#include <jni.h>
#include <cstring>

#include "dex_data.h"
#include "zygisk.hpp"

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "SinceCharge", __VA_ARGS__)

namespace {

constexpr const char *kProcess = "com.oplus.battery:ui";

class SinceCharge : public zygisk::ModuleBase {
public:
    void onLoad(zygisk::Api *api, JNIEnv *env) override {
        api_ = api;
        env_ = env;
    }

    void preAppSpecialize(zygisk::AppSpecializeArgs *args) override {
        if (args->nice_name != nullptr) {
            const char *name = env_->GetStringUTFChars(args->nice_name, nullptr);
            if (name != nullptr) {
                target_ = strcmp(name, kProcess) == 0;
                env_->ReleaseStringUTFChars(args->nice_name, name);
            }
        }
        if (env_->ExceptionCheck()) env_->ExceptionClear();
        if (!target_) api_->setOption(zygisk::DLCLOSE_MODULE_LIBRARY);
    }

    void postAppSpecialize(const zygisk::AppSpecializeArgs *) override {
        if (!target_) return;
        start();
        if (env_->ExceptionCheck()) {
            env_->ExceptionDescribe();
            env_->ExceptionClear();
            LOGE("start failed, stock screen stays unchanged");
        }
    }

    void preServerSpecialize(zygisk::ServerSpecializeArgs *) override {
        api_->setOption(zygisk::DLCLOSE_MODULE_LIBRARY);
    }

private:
    void start() {
        jclass loaderClass = env_->FindClass("java/lang/ClassLoader");
        if (loaderClass == nullptr) return;
        jmethodID getSystem = env_->GetStaticMethodID(
                loaderClass, "getSystemClassLoader", "()Ljava/lang/ClassLoader;");
        if (getSystem == nullptr) return;
        jobject parent = env_->CallStaticObjectMethod(loaderClass, getSystem);
        if (env_->ExceptionCheck()) return;

        jobject buffer = env_->NewDirectByteBuffer(
                const_cast<unsigned char *>(kDex), static_cast<jlong>(sizeof(kDex)));
        if (buffer == nullptr) return;
        jclass memClass = env_->FindClass("dalvik/system/InMemoryDexClassLoader");
        if (memClass == nullptr) return;
        jmethodID ctor = env_->GetMethodID(
                memClass, "<init>", "(Ljava/nio/ByteBuffer;Ljava/lang/ClassLoader;)V");
        if (ctor == nullptr) return;
        jobject loader = env_->NewObject(memClass, ctor, buffer, parent);
        if (loader == nullptr || env_->ExceptionCheck()) return;

        jmethodID loadClass = env_->GetMethodID(
                loaderClass, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
        if (loadClass == nullptr) return;
        jstring name = env_->NewStringUTF("io.github.sincecharge.Entry");
        auto entry = static_cast<jclass>(env_->CallObjectMethod(loader, loadClass, name));
        if (entry == nullptr || env_->ExceptionCheck()) return;
        jmethodID init = env_->GetStaticMethodID(entry, "init", "()V");
        if (init == nullptr) return;
        env_->CallStaticVoidMethod(entry, init);
    }

    zygisk::Api *api_ = nullptr;
    JNIEnv *env_ = nullptr;
    bool target_ = false;
};

}  // namespace

REGISTER_ZYGISK_MODULE(SinceCharge)
