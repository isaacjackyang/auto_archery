"""Build JNI libraries using the installed Rust toolchain and Android NDK."""
import os, platform, shutil, subprocess, sys
from pathlib import Path
root = Path(__file__).resolve().parent
out = Path(sys.argv[1]).resolve()
targets = {
    'arm64-v8a': 'aarch64-linux-android',
    'armeabi-v7a': 'armv7-linux-androideabi',
    'x86_64': 'x86_64-linux-android',
    'x86': 'i686-linux-android',
}
win = os.name == 'nt'
def cargo(*args, **env):
    subprocess.run(['cargo', 'build', '--locked', '--release', *args], cwd=root,
                   env={**os.environ, 'CARGO_TARGET_DIR': str(root/'target'), **env}, check=True)
if len(sys.argv)>2 and sys.argv[2]=='host':
    cargo()
    name = 'session_core.dll' if win else ('libsession_core.dylib' if sys.platform=='darwin' else 'libsession_core.so')
    out.mkdir(parents=True,exist_ok=True)
    shutil.copy2(root/'target'/'release'/name, out/name)
else:
    ndk = os.environ.get('ANDROID_NDK_HOME') or os.environ.get('ANDROID_NDK_ROOT')
    if not ndk:
        sdk = Path(os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT'])
        ndk = sdk/'ndk'/'29.0.14206865'
    tools = Path(ndk)/'toolchains'/'llvm'/'prebuilt'/(platform.system().lower()+'-x86_64')/'bin'
    for abi,target in targets.items():
        clang = target.replace('armv7-', 'armv7a-')+'26-clang'+('.cmd' if win else '')
        key='CARGO_TARGET_'+target.upper().replace('-', '_')+'_LINKER'
        cargo('--target',target,**{key:str(tools/clang)})
        (out/abi).mkdir(parents=True,exist_ok=True)
        shutil.copy2(root/'target'/target/'release'/'libsession_core.so',out/abi)
