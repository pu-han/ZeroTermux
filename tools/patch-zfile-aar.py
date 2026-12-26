#!/usr/bin/env python3
"""Remove com/zp/z_file/util/ZFilePermissionUtil.class from app/libs/z_file.aar.

The class is vendored as readable source at
app/src/main/java/com/zp/z_file/util/ZFilePermissionUtil.java with fixed
Android 11+/targetSdk 37 storage semantics (see that file for the root
cause of the "权限申请失败" toast). Keeping both copies would be a
duplicate-class build error, so the AAR copy is stripped here.

Usage: python3 tools/patch-zfile-aar.py [path-to-z_file.aar]
Idempotent: exits 0 without changes when the class is already absent.
"""
import io
import sys
import zipfile

TARGET = "com/zp/z_file/util/ZFilePermissionUtil.class"
path = sys.argv[1] if len(sys.argv) > 1 else "app/libs/z_file.aar"

with zipfile.ZipFile(path) as aar:
    entries = {name: aar.read(name) for name in aar.namelist()}

classes = entries["classes.jar"]
with zipfile.ZipFile(io.BytesIO(classes)) as jar:
    names = jar.namelist()
    if TARGET not in names:
        print(f"{path}: {TARGET} already absent, nothing to do")
        sys.exit(0)
    kept = {name: jar.read(name) for name in names if name != TARGET}

buf = io.BytesIO()
with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as jar:
    for name, data in kept.items():
        jar.writestr(name, data)
entries["classes.jar"] = buf.getvalue()

with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as aar:
    for name, data in entries.items():
        aar.writestr(name, data)
print(f"{path}: removed {TARGET} (vendored source replaces it)")
