# Credits

- **New World Computing and 3DO** created and originally published *Might and Magic VII: For Blood and Honor*. The game assets, characters, audio, and trademarks belong to their respective rights holders. GOG distributes the Windows edition used for compatibility testing.
- **OpenEnroth maintainers and contributors** built the open-source engine reimplementation, Android foundation, and compatibility work that Duo extends. The fork preserves upstream history and the original [LGPL v3 license](LICENSE). [Project](https://github.com/OpenEnroth/OpenEnroth) · [Contributor history](https://github.com/OpenEnroth/OpenEnroth/graphs/contributors)
- **yakalmighty** led the Duo feature design and tested the port on the Retroid Pocket Duo. Duo-specific development and release preparation were assisted by OpenAI Codex. [Project support](https://ko-fi.com/yakalmighty)
- **Dungeon Crawl Classics**, **RPGClassics** and **Mike's RPG Center** documented quest routes and maps. Duo contains original short hints, and its Guide tab links to those authors' full walkthroughs. [Dungeon Crawl Classics](https://dungeoncrawl-classics.com/might-and-magic/mm7/mm7-guide/) · [RPGClassics](https://shrines.rpgclassics.com/pc/mm7/walk1.shtml) · [Mike's RPG Center](https://mikesrpgcenter.com/mm7/walkthrough.html)

## Libraries and tools

The Android build uses [SDL](https://github.com/libsdl-org/SDL), [OpenAL Soft](https://github.com/kcat/openal-soft), [FFmpeg](https://ffmpeg.org/), [zlib](https://zlib.net/), the [Android NDK](https://developer.android.com/ndk) and the Gradle Android toolchain. The project's [dependency configuration](CMakeModules/Dependencies.cmake), [submodule pins](.gitmodules), and upstream notices identify the exact source dependencies. Each project retains its own license.

### Pinned submodule projects

- [luajit](https://github.com/LuaJIT/LuaJIT)
- [glm](https://github.com/g-truc/glm)
- [googletest](https://github.com/google/googletest)
- [cli11](https://github.com/CLIUtils/CLI11)
- [fmt](https://github.com/fmtlib/fmt)
- [nlohmann_json](https://github.com/nlohmann/json)
- [magic_enum](https://github.com/Neargye/magic_enum)
- [fast_float](https://github.com/fastfloat/fast_float)
- [mio](https://github.com/mandreyel/mio)
- [spdlog](https://github.com/gabime/spdlog)
- [cpplint](https://github.com/cpplint/cpplint)
- [sol2](https://github.com/ThePhD/sol2)
- [imgui](https://github.com/ocornut/imgui)
- [inifile_cpp](https://github.com/Rookfighter/inifile-cpp)
- [small_vector](https://github.com/gharveymn/small_vector)
- [cmrc](https://github.com/vector-of-bool/cmrc)
- [gtest_parallel](https://github.com/google/gtest-parallel)
- [generator](https://github.com/TartanLlama/generator)
- [luajit-cmake](https://github.com/zhaozg/luajit-cmake)
- [lambda2](https://github.com/boostorg/lambda2)
- [tcpp](https://github.com/bnoazx005/tcpp)
- [ztd_text](https://github.com/OpenEnroth/ztd_text)
- [cpptrace](https://github.com/jeremy-rifkin/cpptrace)
- [subprocess](https://github.com/sheredom/subprocess.h)
