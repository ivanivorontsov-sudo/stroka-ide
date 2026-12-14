#!/bin/sh
set -e
cd "$(dirname "$0")"
x86_64-w64-mingw32-gcc -Os -s -municode -mwindows -Wall -Werror=implicit-function-declaration -o jar-launch.exe jar-launch.c -static -lshell32 -luser32
x86_64-w64-mingw32-gcc -Os -s -municode -mwindows -Wall -o py-launch.exe py-launch.c -static -luser32
ls -l jar-launch.exe py-launch.exe
