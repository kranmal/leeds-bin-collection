#!/bin/sh
# Tests the app's logic on a Mac. Needs only the Swift command line tools, not Xcode.
set -e
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
swiftc -swift-version 5 Shared/Day.swift Shared/Words.swift Shared/Model.swift App/Lookup.swift Tests/main.swift -o "$out/test"
"$out/test"
