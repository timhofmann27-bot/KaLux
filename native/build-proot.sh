#!/usr/bin/env bash
#
# Baut proot, libtalloc und libandroid-shmem mit dem Android NDK aus dem Quellcode.
# Wird von Gradle aufgerufen (Task buildProot in app/build.gradle.kts):
#
#   native/build-proot.sh <abi> <arbeitsordner> <zielordner>
#
# Braucht das NDK r29 sowie bash, curl, make, awk und sha256sum. Das NDK wird in dieser
# Reihenfolge gesucht: ANDROID_NDK_HOME, ANDROID_NDK_ROOT, dann ndk/<version> im SDK.
#
# Die Quellen sind dieselben Versionen, aus denen auch Termux seine Pakete baut.
# Version und SHA-256 stehen fest. Zum Aktualisieren hier beides ändern.

set -euo pipefail

PROOT_VERSION=5.1.107.105
PROOT_URL="https://github.com/termux/proot/archive/refs/tags/v$PROOT_VERSION.tar.gz"
PROOT_SHA256=48430ffaf43d5454912119b621046230f67fba538e914fdb8d993a9e986a585d

TALLOC_VERSION=2.5.0
TALLOC_URL="https://www.samba.org/ftp/talloc/talloc-$TALLOC_VERSION.tar.gz"
TALLOC_SHA256=912afa237510ae542a7733998eb18a12bcda35ab6729c8e2ddb43e8d0ebab007

SHMEM_VERSION=0.7
SHMEM_URL="https://github.com/termux/libandroid-shmem/archive/refs/tags/v$SHMEM_VERSION.tar.gz"
SHMEM_SHA256=1e5ff8459bc0a8c229dd8a94b27d119987e09ef3414331c2b5ebfff20b98e867

NDK_VERSION=29.0.14206865
API=26

# Temp-Ordner der App (KaliEnvironment.tmpDir). libandroid-shmem merkt sich dort, wem ein
# benannter gemeinsamer Speicher gehört. Muss beschreibbar sein, sonst hängt shmget() fest.
APP_TMP=/data/data/io.github.timhofmann27bot.hexdeck/files/tmp/

die() { echo "build-proot: $*" >&2; exit 1; }

[ $# -eq 3 ] || die "Aufruf: $0 <abi> <arbeitsordner> <zielordner>"
abi=$1
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$2" "$3"
work=$(cd "$2" && pwd)
out=$(cd "$3" && pwd)

case $abi in
    arm64-v8a) triple=aarch64-linux-android; triple32=armv7a-linux-androideabi ;;
    x86_64)    triple=x86_64-linux-android;  triple32=i686-linux-android ;;
    *) die "ABI $abi wird nicht unterstützt" ;;
esac

# --- NDK -------------------------------------------------------------------

ndk=
for dir in "${ANDROID_NDK_HOME:-}" "${ANDROID_NDK_ROOT:-}" \
    "${ANDROID_HOME:+$ANDROID_HOME/ndk/$NDK_VERSION}"; do
    if [ -n "$dir" ] && [ -d "$dir/toolchains/llvm/prebuilt" ]; then ndk=$dir; break; fi
done
[ -n "$ndk" ] || die "Android NDK $NDK_VERSION fehlt. Installieren mit:
  sdkmanager 'ndk;$NDK_VERSION'
oder in Android Studio: SDK Manager > SDK Tools > NDK (Side by side).
Zum Entwickeln geht es auch ohne NDK: ./gradlew assembleDebug -PprebuiltProot"
grep -q "^Pkg.Revision = $NDK_VERSION" "$ndk/source.properties" ||
    echo "build-proot: Achtung, $ndk ist nicht NDK $NDK_VERSION" >&2

bin=$(echo "$ndk"/toolchains/llvm/prebuilt/*/bin)
[ -x "$bin/clang" ] || die "Kein clang in $bin"
cc=$bin/$triple$API-clang
cc32=$bin/$triple32$API-clang

# --- Quellen ---------------------------------------------------------------

downloads=$work/downloads
src=$work/$abi

# fetch <name> <url> <sha256>: lädt, prüft und entpackt nach $src/<name>
fetch() {
    local file=$downloads/$1-${3:0:12}.tar.gz
    mkdir -p "$downloads" "$src/$1"
    if [ ! -f "$file" ]; then
        echo "Lade $2"
        curl -fsSL --retry 3 -o "$file.part" "$2"
        mv "$file.part" "$file"
    fi
    if ! echo "$3  $file" | sha256sum -c --quiet -; then
        mv "$file" "$file.falsch"
        die "Prüfsumme von $2 stimmt nicht"
    fi
    tar xzf "$file" -C "$src/$1" --strip-components=1
}

rm -rf "$src"
fetch proot "$PROOT_URL" "$PROOT_SHA256"
fetch talloc "$TALLOC_URL" "$TALLOC_SHA256"
fetch shmem "$SHMEM_URL" "$SHMEM_SHA256"

# Keine Pfade dieses Rechners in die Binaries schreiben, sonst sind sie nicht reproduzierbar.
common="-O2 -fstack-protector-strong -ffile-prefix-map=$src=."
hardening="-Wl,-z,relro,-z,now,-z,noexecstack,--build-id=none"

sysroot=$src/sysroot
mkdir -p "$sysroot/include/sys" "$sysroot/lib"

# --- libtalloc -------------------------------------------------------------

echo "Baue libtalloc $TALLOC_VERSION ($abi)"
IFS=. read -r major minor release <<<"$TALLOC_VERSION"
# Der soname muss libtalloc.so.2 bleiben: KaliEnvironment legt dafür einen Link an.
"$cc" $common -fPIC -shared -D_GNU_SOURCE \
    -DTALLOC_BUILD_VERSION_MAJOR="$major" \
    -DTALLOC_BUILD_VERSION_MINOR="$minor" \
    -DTALLOC_BUILD_VERSION_RELEASE="$release" \
    -I"$here/talloc" -I"$src/talloc" \
    $hardening -Wl,-soname,libtalloc.so.2 \
    -o "$sysroot/lib/libtalloc.so" "$src/talloc/talloc.c"
cp "$src/talloc/talloc.h" "$sysroot/include/"

# --- libandroid-shmem ------------------------------------------------------

echo "Baue libandroid-shmem $SHMEM_VERSION ($abi)"
"$cc" $common -fPIC -shared -std=c11 -D_PATH_TMP="\"$APP_TMP\"" \
    $hardening -Wl,--version-script="$src/shmem/exports.txt" -Wl,-soname,libandroid-shmem.so \
    -o "$sysroot/lib/libandroid-shmem.so" "$src/shmem/shmem.c" -llog -landroid
cp "$src/shmem/shm.h" "$sysroot/include/sys/shm.h"

# --- proot -----------------------------------------------------------------

echo "Baue proot $PROOT_VERSION ($abi)"
# Das Makefile baut den 32-Bit-Loader mit "-m32". Der NDK-Compiler braucht dafür einen
# eigenen Aufruf, deshalb hier abschalten und unten getrennt bauen. proot selbst weiß
# weiter über arch.h, dass es ihn gibt.
sed -i '/^\$(eval \$(call define_from_arch.h,,HAS_LOADER_32BIT))$/d' "$src/proot/src/GNUmakefile"
# In dieser Datei fehlt upstream ein #include, das der NDK-Compiler verlangt.
sed -i '1a #include <string.h>' "$src/proot/src/extension/ashmem_memfd/ashmem_memfd.c"
# GIT=false verhindert, dass die Version dieses Repos als proot-Version eingetragen wird.
proot_make() {
    CPPFLAGS="-DARG_MAX=131072 -DVERSION=\\\"$PROOT_VERSION\\\" -I$sysroot/include" \
    CFLAGS="$common" \
    LDFLAGS="-L$sysroot/lib $hardening" \
        make -C "$src/proot/src" -j"$(nproc)" CC="$cc" GIT=false \
        PROOT_WITH_LIBANDROID_SHMEM=true PROOT_UNBUNDLE_LOADER=. "$@"
}
proot_make loader/loader
# Das Makefile erzeugt loader-info.c mit einem awk-Skript, das nur mit gawk läuft.
# Hier dasselbe ohne gawk: Abstand zweier Symbole im Loader (nur arm64 braucht ihn).
symbol() { "$bin/llvm-nm" "$src/proot/src/loader/loader" | awk -v n="$1" '$3 == n { print $1 }'; }
if [ -n "$(symbol pokedata_workaround)" ]; then
    {
        echo "#include <unistd.h>"
        echo "const ssize_t offset_to_pokedata_workaround=$((0x$(symbol pokedata_workaround) - 0x$(symbol _start)));"
    } > "$src/proot/src/loader/loader-info.c"
fi
proot_make proot

# Kleiner Starter für 32-Bit-Programme in Kali
loader32_define() {
    "$cc32" -E -dM -DNO_LIBC_HEADER "$src/proot/src/arch.h" | awk -v n="$1" '$2 == n { print $3 }'
}
address=$(loader32_define LOADER_ADDRESS)
[ -n "$address" ] || die "LOADER_ADDRESS für $triple32 nicht gefunden"
(
    cd "$src/proot/src"
    "$cc32" -O2 -D_FILE_OFFSET_BITS=64 -D_GNU_SOURCE -I. -fPIC -ffreestanding \
        $(loader32_define LOADER_ARCH_CFLAGS) -ffile-prefix-map="$src"=. \
        -static -nostdlib -Wl,--build-id=none,-Ttext="$address",--rosegment,-z,noexecstack \
        -o loader/loader32 loader/loader.c loader/assembly.S
)

# --- Ablegen ---------------------------------------------------------------

# Android entpackt nur Dateien namens lib*.so ins nativeLibraryDir, und nur dort sind
# sie ausführbar. Ohne .comment steht keine Compiler-Version in den Dateien.
install_so() {
    "$bin/llvm-strip" --strip-all -R .comment -o "$out/$2" "$1"
    chmod 755 "$out/$2"
}
install_so "$src/proot/src/proot"             libproot.so
install_so "$src/proot/src/loader/loader"     libproot-loader.so
install_so "$src/proot/src/loader/loader32"   libproot-loader32.so
install_so "$sysroot/lib/libtalloc.so"        libtalloc.so
install_so "$sysroot/lib/libandroid-shmem.so" libandroid-shmem.so

rm -rf "$src"
echo "Fertig: $out"
