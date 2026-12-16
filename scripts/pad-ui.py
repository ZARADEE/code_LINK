"""Limited real-device UI smoke helpers for the Code Link application."""
from pathlib import Path
import subprocess, xml.etree.ElementTree as ET, re, sys, time, os, socket
root=Path(__file__).resolve().parent.parent
exe=str(root/'.tools/platform-tools/adb.exe')
serial=os.environ.get('CODELINK_TEST_SERIAL','HA20KTKJ')
def server_running(port):
    try:
        with socket.create_connection(('127.0.0.1', int(port)), timeout=.2): return True
    except OSError:
        return False

# Query existing servers first. Probing an unused port with adb itself starts
# another server, which can claim the same USB device and interrupt a test.
configured_port=os.environ.get('CODELINK_ADB_PORT')
ports=[configured_port] if configured_port else [p for p in ('5037','5038') if server_running(p)]
if not ports: ports=['5037']
def device_ready(port):
    try:
        return subprocess.run([exe,'-P',port,'-s',serial,'get-state'],capture_output=True,timeout=10).stdout.strip()==b'device'
    except subprocess.TimeoutExpired:
        return False

port=next((p for p in ports if device_ready(p)),None)
if port is None:raise RuntimeError('The selected Android test device is not connected through ADB: '+serial)
adb=[exe,'-P',port,'-s',serial]
def call(*args):
    return subprocess.run(adb+list(args),check=True,capture_output=True,timeout=20).stdout.decode('utf-8',errors='replace')
def tree():
    # uiautomator can exit 0 with an idle-timeout error. Never read the old dump
    # in that case: it can describe a different tab or a previous app version.
    for _ in range(3):
        result=call('shell','uiautomator','dump','--compressed','/sdcard/codelink-test.xml')
        if 'dumped to' in result:
            return ET.fromstring(call('shell','cat','/sdcard/codelink-test.xml'))
        time.sleep(.3)
    raise RuntimeError('UI hierarchy dump did not produce a fresh snapshot: '+result)
def find(desc):
    for _ in range(3):
        for n in tree().iter('node'):
            if n.get('content-desc')==desc or n.get('text')==desc:
                coords=list(map(int,re.findall(r'\d+',n.get('bounds'))))
                return n,[(coords[0]+coords[2])//2,(coords[1]+coords[3])//2]
        time.sleep(.5)
    raise RuntimeError('UI element absent: '+desc)
def tap(desc):
    n,p=find(desc)
    if n.get('enabled')!='true':raise RuntimeError('UI element disabled: '+desc)
    call('shell','input','tap',*map(str,p))
if __name__=='__main__' and len(sys.argv)>1 and sys.argv[1]=='send':
    tap('command-input')
    call('shell','input','text',sys.argv[2].replace(' ','%s'))
    call('shell','input','keyevent','4')
    time.sleep(.3)
    tap('send-command')
elif __name__=='__main__' and len(sys.argv)>1 and sys.argv[1]=='tap':tap(sys.argv[2])
elif __name__=='__main__' and len(sys.argv)>1 and sys.argv[1]=='dump':
    for n in tree().iter('node'):
        if n.get('text') or n.get('content-desc'):print(n.attrib)
elif __name__=='__main__' and len(sys.argv)>1 and sys.argv[1]=='capture':
    call('shell','screencap','-p','/sdcard/codelink-test.png')
    call('pull','/sdcard/codelink-test.png',sys.argv[2])
