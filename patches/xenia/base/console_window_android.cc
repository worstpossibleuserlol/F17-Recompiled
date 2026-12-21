// Android has no interactive POSIX terminal window. Xenia's console is
// disabled for the Android app; logging continues through Android logcat.
#include "xenia/base/console_window.h"

namespace xe {
std::unique_ptr<ConsoleWindow> ConsoleWindow::Create() { return nullptr; }
}  // namespace xe
