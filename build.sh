#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
bt="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
out=build
mkdir -p "$out"
tmp=$(mktemp -d "$out/tmp.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/compiler" "$tmp/assets"
javac -encoding UTF-8 --release 8 -d "$tmp/compiler" src/dev/rys/keys/{Layout,DictionaryIndex,SwipePath}.java tools/CompileDictionary.java
java -cp "$tmp/compiler" dev.rys.keys.CompileDictionary "$tmp/assets"
cp assets/*NOTICE.txt "$tmp/assets/"
"$bt/aapt2" compile --dir res -o "$tmp/res.zip"
mkdir "$tmp/generated"
"$bt/aapt2" link --java "$tmp/generated" -I "$platform" --manifest AndroidManifest.xml -A "$tmp/assets" -0 kdx -o "$tmp/base.apk" "$tmp/res.zip"
mkdir "$tmp/classes"
javac -encoding UTF-8 --release 8 -cp "$platform" -d "$tmp/classes" src/dev/rys/keys/*.java "$tmp/generated/dev/rys/keys/R.java"
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
"$bt/d8" --min-api 24 --lib "$platform" --output "$tmp" "$tmp/classes.jar"
jar uf "$tmp/base.apk" -C "$tmp" classes.dex
"$bt/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
key="$out/local-debug.jks"
if [[ ! -f "$key" ]]; then
    keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias local -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=keyboard Local Debug"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out "$tmp/keyboard.apk" "$tmp/aligned.apk"
"$bt/apksigner" verify "$tmp/keyboard.apk"
mv "$tmp/keyboard.apk" "$out/keyboard.apk"
