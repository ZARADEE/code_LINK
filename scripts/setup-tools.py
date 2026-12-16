"""Fetch pinned Windows build inputs; verify downloads before extracting them."""
from pathlib import Path
import hashlib
import shutil
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent.parent
TOOLS = ROOT / ".tools"
INPUTS = [
    # JVM tests need an actual JSON implementation, not Android's stub methods.
    ("json-test.jar", "https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar",
     "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed", None),
    ("build-tools-35.zip", "https://dl.google.com/android/repository/build-tools_r35_windows.zip",
     "5753c679a1b90bcf6fbc9945a2ce39dfb9e74f1df0831a1e1866ae5b594326f0", "android-sdk/build-tools"),
    ("platform-35.zip", "https://dl.google.com/android/repository/platform-35_r02.zip",
     "0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0", "android-sdk/platforms"),
    ("platform-tools-latest-windows.zip", "https://dl.google.com/android/repository/platform-tools_r37.0.1-win.zip",
     "45f4d63113e895ebde0c90f194099a4676b6ac653bd28d54314a9e022bbc1a99", "."),
    ("zxing-core.jar", "https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar",
     "8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82", None),
    # Standalone compiler dependencies. Only kotlin-stdlib.jar enters D8.
    ('kotlin-2.0.21/lib/kotlin-compiler.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-compiler/2.0.21/kotlin-compiler-2.0.21.jar', '0e272ff5af49e060b85c4ba7cbdb3518f15f7b2426f591cdf8fd2d704a28c077', None),
    ('kotlin-2.0.21/lib/kotlin-stdlib.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.0.21/kotlin-stdlib-2.0.21.jar', 'f31cc53f105a7e48c093683bbd5437561d1233920513774b470805641bedbc09', None),
    ('kotlin-2.0.21/lib/kotlin-script-runtime.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-script-runtime/2.0.21/kotlin-script-runtime-2.0.21.jar', '9c111f8d08ade455566272d561921adc2b2cb6b7a4ccee38d9829c5e3a1ca6a3', None),
    ('kotlin-2.0.21/lib/kotlin-reflect.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-reflect/1.6.10/kotlin-reflect-1.6.10.jar', '3277ac102ae17aad10a55abec75ff5696c8d109790396434b496e75087854203', None),
    ('kotlin-2.0.21/lib/trove4j.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/intellij/deps/trove4j/1.0.20200330/trove4j-1.0.20200330.jar', 'c5fd725bffab51846bf3c77db1383c60aaaebfe1b7fe2f00d23fe1b7df0a439d', None),
    ('kotlin-2.0.21/lib/kotlinx-coroutines-core-jvm.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.6.4/kotlinx-coroutines-core-jvm-1.6.4.jar', 'c24c8bb27bb320c4a93871501a7e5e0c61607638907b197aef675513d4c820be', None),
    ('kotlin-2.0.21/lib/annotations.jar', 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0.jar', 'ace2a10dc8e2d5fd34925ecac03e4988b2c0f851650c94b8cef49ba1bd111478', None),
]


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def main():
    TOOLS.mkdir(exist_ok=True)
    for name, url, digest, destination in INPUTS:
        archive = TOOLS / name
        archive.parent.mkdir(parents=True, exist_ok=True)
        if not archive.exists() or sha256(archive) != digest:
            partial = archive.with_suffix(archive.suffix + ".part")
            print("Downloading", name, flush=True)
            with urllib.request.urlopen(url, timeout=90) as response, partial.open("wb") as output:
                shutil.copyfileobj(response, output)
            if sha256(partial) != digest:
                raise RuntimeError("SHA256 mismatch: " + name)
            partial.replace(archive)
        if destination is not None:
            target = (TOOLS / destination).resolve()
            with zipfile.ZipFile(archive) as zipped:
                for member in zipped.infolist():
                    extracted = (target / member.filename).resolve()
                    if not extracted.is_relative_to(target):
                        raise RuntimeError("Unsafe archive entry: " + member.filename)
                    # Repeated setup must not overwrite a verified, running adb.exe.
                    # Compare bytes, so altered or incomplete extractions are repaired.
                    if not member.is_dir() and extracted.is_file() and extracted.stat().st_size == member.file_size:
                        with zipped.open(member) as stream:
                            if sha256(extracted) == hashlib.file_digest(stream, 'sha256').hexdigest():
                                continue
                    zipped.extract(member, target)
        print("Verified", name, flush=True)


if __name__ == "__main__":
    main()
