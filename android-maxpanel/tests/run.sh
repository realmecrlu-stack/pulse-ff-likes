#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
g++ -std=c++17 -Wall -Wextra -Werror app/src/main/jni/AimCore.cpp tests/test_aim_core.cpp -o /tmp/max_aim_ios_test
/tmp/max_aim_ios_test
