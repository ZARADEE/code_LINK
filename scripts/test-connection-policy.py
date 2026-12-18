"""Windows/Android acceptance using an already paired test phone; preserves credentials.

Run with the Chinese Android build and no terminal interaction in progress.
Temporarily toggles the host remote endpoint; ends with Automatic/Remote connected.
"""
import argparse
import json
import re
import struct
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--serial', required=True)
    parser.add_argument('--adb-port', default='5038')
    parser.add_argument('--instance', required=True)
    args = parser.parse_args()
    adb_path = ROOT / '.tools/platform-tools/adb.exe'
    report = {}

    def adb(*parts):
        return subprocess.check_output([str(adb_path), '-P', args.adb_port, '-s', args.serial, *parts],
                                       encoding='utf-8', errors='replace', timeout=25)

    def runtime():
        text = adb('shell', 'dumpsys', 'activity', 'service', 'com.codelink.app/.LinkService')
        match = re.search(r'CodeLinkRuntime=(.*)', text)
        return json.loads(match[1]) if match else {}

    def wait(predicate, timeout=40):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            value = runtime()
            if predicate(value):
                return value
            time.sleep(.5)
        raise AssertionError('Expected state not reached: ' + json.dumps(runtime(), ensure_ascii=True))

    def tree():
        adb('shell', 'uiautomator', 'dump', '/sdcard/codelink-policy.xml')
        return list(ET.fromstring(adb('shell', 'cat', '/sdcard/codelink-policy.xml')).iter('node'))

    def tap(target):
        node = next(n for n in tree() if target in (n.get('text'), n.get('content-desc')))
        a, b, c, d = map(int, re.findall(r'\d+', node.get('bounds')))
        adb('shell', 'input', 'tap', str((a+c)//2), str((b+d)//2))

    def open_connection():
        if any(n.get('content-desc') == 'home-quick-connect' for n in tree()):
            tap('home-quick-connect')
        tap('connect-device')

    def choose(mode):
        open_connection()
        tap('connection-mode-' + str(mode))
        tap('connection-start')

    def restart():
        adb('shell', 'am', 'force-stop', 'com.codelink.app')
        adb('shell', 'am', 'start', '-n', 'com.codelink.app/.MainActivity')

    def remote(enabled):
        with open('\\\\.\\pipe\\CodeLink.Local.v1.' + args.instance, 'r+b', buffering=0) as pipe:
            def send(value):
                data = json.dumps(value).encode()
                pipe.write(struct.pack('>I', len(data)) + data)
            def exact(size):
                data = b''
                while len(data) < size:
                    block = pipe.read(size-len(data))
                    if not block:
                        raise EOFError()
                    data += block
                return data
            def read():
                size = struct.unpack('>I', exact(4))[0]
                assert 2 <= size <= 1048576
                return json.loads(exact(size))
            send({'type': 'hello'})
            assert read()['type'] == 'welcome'
            ident = uuid.uuid4().hex
            send({'type': 'action', 'action': 'remoteAccess', 'id': ident, 'enabled': enabled})
            while True:
                value = read()
                if value['type'] == 'result' and value['id'] == ident:
                    assert value['result']['ok'], value['result'].get('error')
                    return

    def connected(transport):
        return wait(lambda value: value.get('online') and value.get('activeTransport') == transport)

    try:
        choose(4)
        value = connected('Remote')
        assert value['policy']['selection'] == 'Auto'
        report['defaultRemoteFirst'] = True
        remote(False)
        value = connected('USB')
        assert any('远程' in line for line in value['attempts'])
        report['remoteFailureFallsBackToUsb'] = True
        report['fallbackAttempts'] = value['attempts']
        remote(True)
        # An available higher-priority transport must not interrupt a working USB stream.
        for _ in range(6):
            time.sleep(1)
            assert runtime().get('activeTransport') == 'USB'
        report['healthyFallbackConnectionRemainsStable'] = True
        restart()
        connected('Remote')
        report['automaticColdStartRestoresPriority'] = True

        choose(0)
        connected('USB')
        restart()
        value = connected('USB')
        assert value['policy']['selection'] == 'USB'
        report['fixedUsbSurvivesRelaunch'] = True

        choose(3)
        connected('Remote')
        remote(False)
        wait(lambda value: not value.get('online'))
        time.sleep(20)
        value = runtime()
        assert not value.get('online') and value['policy']['selection'] == 'Remote'
        assert all('USB' not in line for line in value['attempts'])
        report['fixedRemoteFailureNeverFallsBackToUsb'] = True
        remote(True)
        connected('Remote')

        choose(4)
        connected('Remote')
        open_connection()
        tap('自动连接顺序')
        tap('auto-up-USB')
        tap('auto-enabled-Bluetooth')
        tap('保存')
        tap('取消')
        assert runtime()['policy']['order'][0] == 'USB'
        restart()
        value = connected('USB')
        assert value['policy']['disabled'] == ['Bluetooth']
        report['customOrderAndDisabledTransportPersist'] = True

        open_connection()
        tap('自动连接顺序')
        tap('auto-up-Remote')
        tap('auto-enabled-Bluetooth')
        tap('保存')
        tap('取消')
        restart()
        value = connected('Remote')
        assert value['policy'] == {'selection': 'Auto', 'order': ['Remote', 'USB', 'Wi-Fi', 'Bluetooth'], 'disabled': []}
        report['finalPolicy'] = value['policy']
        report['remotePath'] = value['remote'].get('path')
        report['passed'] = True
    finally:
        remote(True)
        report['date'] = time.strftime('%Y-%m-%d')
        report['model'] = adb('shell', 'getprop', 'ro.product.model').strip()
        report['limits'] = ['Physical Bluetooth, LAN, tablet and cellular-network switching were not exercised in this run.']
        (ROOT / 'research/connection-policy-acceptance.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
        print(json.dumps(report, ensure_ascii=True))


if __name__ == '__main__':
    main()
