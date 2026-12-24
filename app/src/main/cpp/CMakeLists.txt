cmake_minimum_required(VERSION 3.22.1)
project(nexora_window LANGUAGES CXX)

add_library(nexora_window SHARED android_window_bridge.cpp)
find_library(android-lib android)
find_library(log-lib log)
target_compile_features(nexora_window PRIVATE cxx_std_17)
target_compile_options(nexora_window PRIVATE -Wall -Wextra -Werror=return-type -fvisibility=hidden)
target_link_libraries(nexora_window PRIVATE ${android-lib} ${log-lib})
