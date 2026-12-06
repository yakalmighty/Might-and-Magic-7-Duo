#pragma once

#include <memory>

class FileSystem;

// Returns a read-only view of the directory selected through Android's document picker.
std::unique_ptr<FileSystem> openAndroidGameData();
