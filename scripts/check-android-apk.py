"""Verify Android runtime classes, assets and migration dependencies in a built APK."""
import argparse
from pathlib import Path
import re
import struct
import zipfile


def dex_classes(data):
    if data[:4] != b'dex\n':
        raise ValueError('Invalid DEX header')
    string_count, strings_at, type_count, types_at = struct.unpack_from('<4I', data, 56)
    strings = []
    for index in range(string_count):
        offset, = struct.unpack_from('<I', data, strings_at + 4 * index)
        while data[offset] & 128:
            offset += 1
        offset += 1  # Skip the ULEB128 UTF-16 string length.
        end = data.index(0, offset)
        strings.append(data[offset:end].decode('utf-8', errors='replace'))
    types = [strings[struct.unpack_from('<I', data, types_at + 4 * i)[0]] for i in range(type_count)]
    count, offset = struct.unpack_from('<2I', data, 96)
    return {types[struct.unpack_from('<I', data, offset + 32 * i)[0]] for i in range(count)}


def check(apk, probe=False):
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise ValueError('APK contains duplicate ZIP entries')
        dex = sorted(n for n in names if re.fullmatch(r'classes(?:[2-9]|[1-9][0-9]+)?\.dex', n))
        if not dex:
            raise ValueError('APK contains no DEX')
        classes = set()
        for name in dex:
            current = dex_classes(archive.read(name))
            if current & classes:
                raise ValueError('Duplicate classes across DEX files')
            classes.update(current)
        expected = {'Lkotlin/jvm/internal/Intrinsics;', 'Lkotlin/Unit;', 'Lcom/codelink/app/RemoteNative;'}
        if probe:
            expected.add('Lcom/codelink/remoteprobe/ProbeActivity;')
        else:
            source = Path(__file__).resolve().parent.parent / 'android/app/src/main/java/com/codelink/app'
            expected.update('Lcom/codelink/app/' + p.stem + ';' for p in source.glob('*.kt'))
            expected.add('Lcom/codelink/app/MainActivity$TerminalBridge;')
        if missing := expected - classes:
            raise ValueError(f'Missing application/runtime classes: {sorted(missing)}')
        excluded = ('Lorg/jetbrains/kotlin/', 'Lkotlin/reflect/jvm/internal/', 'Lkotlinx/coroutines/', 'Lgnu/trove/')
        if any(c.startswith(excluded) for c in classes):
            raise ValueError('Compiler-only dependencies were bundled into the APK')
        assets = {'lib/arm64-v8a/libcodelink_remote.so', 'assets/licenses/Kotlin.txt',
                  'assets/licenses/Kotlin-NOTICE.txt', 'assets/licenses/remote-third-party.txt'}
        if not probe:
            source = Path(__file__).resolve().parent.parent / 'android/app/src/main/assets'
            assets.update('assets/' + p.relative_to(source).as_posix() for p in source.rglob('*') if p.is_file())
        if missing := assets - set(names):
            raise ValueError(f'Missing native library/assets: {sorted(missing)}')
        if 'Apache License' not in archive.read('assets/licenses/Kotlin.txt').decode('utf-8'):
            raise ValueError('Kotlin license is missing its license text')
    print(f'APK verified: {len(classes)} classes, {len(dex)} DEX, native library, assets and Kotlin notices')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    parser.add_argument('--probe', action='store_true')
    args = parser.parse_args()
    check(args.apk, args.probe)
