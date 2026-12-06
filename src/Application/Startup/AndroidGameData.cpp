#include "AndroidGameData.h"

#include <charconv>
#include <map>
#include <memory>
#include <string>
#include <string_view>
#include <vector>

#include <jni.h>
#include <SDL3/SDL.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include "Library/FileSystem/Interface/ReadOnlyFileSystem.h"
#include "Utility/Exception.h"
#include "Utility/Streams/BlobInputStream.h"
#include "Utility/String/Encoding.h"

namespace {
class AndroidGameData : public ReadOnlyFileSystem {
 public:
    AndroidGameData(JNIEnv *env, jobject activity, jmethodID open, jobjectArray entries)
        : _activity(env->NewGlobalRef(activity)), _open(open) {
        _files.emplace("", FileStat(FILE_DIRECTORY, 0));
        for (jsize i = 0; i < env->GetArrayLength(entries); ++i) {
            auto value = static_cast<jstring>(env->GetObjectArrayElement(entries, i));
            const jchar *chars = env->GetStringChars(value, nullptr);
            std::string encoded = txt::utf16ToUtf8(std::u16string_view(
                reinterpret_cast<const char16_t *>(chars), env->GetStringLength(value)));
            env->ReleaseStringChars(value, chars);
            env->DeleteLocalRef(value);
            size_t separator = encoded.find('\t');
            if (separator == std::string::npos) continue;
            std::int64_t bytes = 0;
            if (std::from_chars(encoded.data(), encoded.data() + separator, bytes).ec != std::errc()) continue;
            std::string name = encoded.substr(separator + 1);
            auto type = bytes < 0 ? FILE_DIRECTORY : FILE_REGULAR;
            _files.emplace(name, FileStat(type, bytes < 0 ? 0 : bytes));
            FileSystemPath path(name);
            _children[std::string(path.parent().str())].emplace_back(std::string(path.name()), type);
        }
    }

    ~AndroidGameData() override {
        if (auto *env = static_cast<JNIEnv *>(SDL_GetAndroidJNIEnv()))
            env->DeleteGlobalRef(_activity);
    }

 private:
    bool _exists(FileSystemPathView path) const override { return _files.contains(path.str()); }

    FileStat _stat(FileSystemPathView path) const override {
        auto it = _files.find(path.str());
        return it == _files.end() ? FileStat() : it->second;
    }

    void _ls(FileSystemPathView path, std::vector<DirectoryEntry> *entries) const override {
        auto it = _children.find(path.str());
        if (it != _children.end())
            entries->insert(entries->end(), it->second.begin(), it->second.end());
    }

    Blob _read(FileSystemPathView path) const override {
        auto *env = static_cast<JNIEnv *>(SDL_GetAndroidJNIEnv());
        std::u16string name = txt::utf8ToUtf16(path.str());
        jstring javaName = env->NewString(reinterpret_cast<const jchar *>(name.data()), name.size());
        int fd = env->CallIntMethod(_activity, _open, javaName);
        env->DeleteLocalRef(javaName);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            throw Exception("Android could not open '{}'", _displayPath(path));
        }
        if (fd < 0) throw Exception("Cannot open '{}'", _displayPath(path));

        struct stat info = {};
        if (fstat(fd, &info) != 0 || !S_ISREG(info.st_mode) || info.st_size < 0) {
            close(fd);
            throw Exception("Selected game data is not a readable local file: '{}'", _displayPath(path));
        }
        size_t size = info.st_size;
        if (!size) {
            close(fd);
            return Blob().withDisplayPath(_displayPath(path));
        }
        void *data = mmap(nullptr, size, PROT_READ, MAP_PRIVATE, fd, 0);
        close(fd);
        if (data == MAP_FAILED) throw Exception("Cannot map '{}'", _displayPath(path));
        return Blob::custom(data, size, std::shared_ptr<void>(data, [size](void *address) {
            munmap(address, size);
        })).withDisplayPath(_displayPath(path));
    }

    std::unique_ptr<InputStream> _openForReading(FileSystemPathView path) const override {
        return std::make_unique<BlobInputStream>(_read(path));
    }

    std::string _displayPath(FileSystemPathView path) const override {
        return "Android game folder/" + std::string(path.str());
    }

    jobject _activity;
    jmethodID _open;
    std::map<std::string, FileStat, std::less<>> _files;
    std::map<std::string, std::vector<DirectoryEntry>, std::less<>> _children;
};
}

std::unique_ptr<FileSystem> openAndroidGameData() {
    auto *env = static_cast<JNIEnv *>(SDL_GetAndroidJNIEnv());
    auto activity = static_cast<jobject>(SDL_GetAndroidActivity());
    if (!env || !activity) return nullptr;
    jclass cls = env->GetObjectClass(activity);
    jmethodID getEntries = env->GetMethodID(cls, "getGameDataEntries", "()[Ljava/lang/String;");
    jmethodID open = env->GetMethodID(cls, "openGameDataFile", "(Ljava/lang/String;)I");
    auto entries = static_cast<jobjectArray>(env->CallObjectMethod(activity, getEntries));
    std::unique_ptr<FileSystem> result;
    if (entries) {
        result = std::make_unique<AndroidGameData>(env, activity, open, entries);
        env->DeleteLocalRef(entries);
    }
    env->DeleteLocalRef(cls);
    env->DeleteLocalRef(activity);
    return result;
}
