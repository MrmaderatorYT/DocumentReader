#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build the small JNI adapter against the pinned LibreOfficeKit public ABI."""
import argparse
from pathlib import Path
import platform
import subprocess
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--ndk',type=Path,required=True)
a=p.parse_args()
root=Path(__file__).resolve().parents[1]
host={'Darwin':'darwin-x86_64','Linux':'linux-x86_64','Windows':'windows-x86_64'}[platform.system()]
compiler=a.ndk/'toolchains/llvm/prebuilt'/host/'bin/clang'
if platform.system()=='Windows':compiler=compiler.with_suffix('.exe')
for abi,triple in [('arm64-v8a','aarch64-linux-android'),('armeabi-v7a','armv7a-linux-androideabi'),('x86_64','x86_64-linux-android'),('x86','i686-linux-android')]:
 output=root/'app/src/main/jniLibs'/abi/'libreader-office-options.so'
 output.parent.mkdir(parents=True,exist_ok=True)
 subprocess.run([str(compiler),'--target='+triple+'23','-shared','-fPIC','-O2','-std=c11','-Werror','-Wl,-z,max-page-size=16384','-I'+str(root/'app/src/main/cpp'),str(root/'app/src/main/cpp/office_options.c'),'-o',str(output)],check=True)
 print(abi,output.stat().st_size,'bytes')
