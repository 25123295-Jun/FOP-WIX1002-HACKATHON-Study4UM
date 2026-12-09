#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
mkdir -p out
echo "Compiling Study4UM (package umstudyspot)..."
javac -encoding UTF-8 -d out umstudyspot/*.java
echo "Starting Study4UM (Console + HTML Web Map)..."
java -cp out umstudyspot.MainApp
