"""Check the compiled JVM contracts consumed by Rust and the terminal WebView."""
import argparse
from pathlib import Path
import re
import subprocess


def inspect(classes, name, verbose=False):
    return subprocess.check_output(
        ['javap', '-classpath', str(classes), '-p', '-v' if verbose else '-s', name],
        encoding='utf-8', errors='replace')


def check(classes, bridge=False):
    native = inspect(classes, 'com.codelink.app.RemoteNative')
    methods = dict(re.findall(
        r'public static (?:final )?native \S+ (\w+)\([^\n]*\);\s+descriptor: (\S+)', native))
    expected = {'start': '(Ljava/lang/String;)J', 'status': '(J)Ljava/lang/String;',
                'stop': '(J)V', 'networkChanged': '(J)V'}
    if methods != expected or len(re.findall(r'\bnative\b', native)) != len(expected):
        raise ValueError(f'JNI static native contract changed: {methods}')
    bytecode = inspect(classes, 'com.codelink.app.RemoteNative', verbose=True)
    if 'major version: 52' not in bytecode or 'java/lang/System.loadLibrary' not in bytecode:
        raise ValueError('RemoteNative must target JVM 8 and initialize the shared library')
    if bridge:
        bytecode = inspect(classes, 'com.codelink.app.MainActivity$TerminalBridge', verbose=True)
        expected = {'keys': '(Ljava/lang/String;)V', 'scroll': '(Ljava/lang/String;IZ)V',
                    'pointer': '(Ljava/lang/String;IILjava/lang/String;)V'}
        for name, descriptor in expected.items():
            method = re.search(r'  public final void ' + name + r'\([^\n]*\);(.*?)(?=\n  (?:public|private|protected)|\n})',
                               bytecode, re.S)
            if not method or ('descriptor: ' + descriptor) not in method[1] or \
                    'android.webkit.JavascriptInterface' not in method[1]:
                raise ValueError(f'WebView bridge contract changed: {name}')
    print('Compiled JNI signatures, JVM target' + (' and WebView bridge' if bridge else '') + ' verified')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('classes', type=Path)
    parser.add_argument('--bridge', action='store_true')
    args = parser.parse_args()
    check(args.classes, args.bridge)
