"""Sign immutable Windows files and final downloads. Verify from a trusted checkout."""
import argparse
import base64
import ctypes
from ctypes import wintypes
import hashlib
import json
import os
import subprocess
from pathlib import Path
import sys

from cryptography.exceptions import InvalidSignature
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey

ROOT = Path(__file__).resolve().parents[1]
PUBLIC = ROOT / "release-ed25519.pub"
WINDOWS = "release-files.json"
DOWNLOADS = "release-downloads.json"
TARGETS = {"windows": "zombie-farm-windows-x64.zip",
           "android": "touchHLE-zombiefarm-android-arm64-fixed.apk"}
CODE = ("游戏管理.exe", "GameManager.ps1", "ManagerWorker.ps1", "GameOutput.cs",
        "MSVCP140.dll", "VCRUNTIME140.dll", "VCRUNTIME140_1.dll",
        "release.json", "touchHLE/touchHLE.exe", "touchHLE/touchHLE_default_options.txt")


def dpapi(payload, protect):
    """Use CurrentUser protection, no password, no UI, no private material in argv."""
    class Blob(ctypes.Structure):
        _fields_ = [("size", wintypes.DWORD), ("data", ctypes.c_void_p)]

    data = ctypes.create_string_buffer(payload)
    source = Blob(len(payload), ctypes.addressof(data))
    result = Blob()
    dll = ctypes.WinDLL("crypt32", use_last_error=True)
    fn = dll.CryptProtectData if protect else dll.CryptUnprotectData
    if not fn(ctypes.byref(source), None, None, None, None, 1, ctypes.byref(result)):
        raise ctypes.WinError(ctypes.get_last_error())
    try:
        return ctypes.string_at(result.data, result.size)
    finally:
        ctypes.memset(result.data, 0, result.size)
        ctypes.windll.kernel32.LocalFree(ctypes.c_void_p(result.data))


def signing_key(init=False):
    if os.name != "nt":
        raise ValueError("Signing requires the maintainer's Windows account.")
    folder = (Path(os.environ["LOCALAPPDATA"]) / "ZombieFarm" / "ReleaseSigning").resolve()
    if not folder.is_absolute() or folder.is_relative_to(ROOT):
        raise ValueError("Refusing to store signing material in the project.")
    key = folder / "ed25519.dpapi"
    if init:
        if PUBLIC.exists() or key.exists():
            raise ValueError("Signing identity already exists. Refusing to replace it.")
        folder.mkdir(parents=True, exist_ok=True)
        signer = Ed25519PrivateKey.generate()
        with key.open("xb") as stream:
            stream.write(dpapi(signer.private_bytes_raw(), True))
        with PUBLIC.open("x", encoding="ascii") as stream:
            stream.write(signer.public_key().public_bytes_raw().hex() + "\n")
    signer = Ed25519PrivateKey.from_private_bytes(dpapi(key.read_bytes(), False))
    if signer.public_key().public_bytes_raw() != public_key():
        raise ValueError("Wrong signing key for this project.")
    return signer


def public_key():
    return bytes.fromhex(PUBLIC.read_text("ascii").strip())


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def checked_manifest(path, kind):
    raw = path.read_bytes()
    signature = path.with_suffix(".sig").read_bytes()
    Ed25519PublicKey.from_public_bytes(public_key()).verify(signature, raw)
    doc = json.loads(raw)
    if doc["kind"] != kind or doc["format"] != 1:
        raise ValueError("Unexpected manifest type.")
    return doc


def write_signed(path, doc):
    signer = signing_key()
    raw = (json.dumps(doc, sort_keys=True, ensure_ascii=False, indent=2) + "\n").encode()
    sig = signer.sign(raw)
    signer.public_key().verify(sig, raw)
    path.write_bytes(raw)
    path.with_suffix(".sig").write_bytes(sig)


def windows_files(folder, release):
    paths = list(CODE) + ["zombie_farm_ipa/" + release["ipa"]["name"]]
    for subdir in ("touchHLE/touchHLE_dylibs", "touchHLE/touchHLE_fonts"):
        resources = sorted(p.relative_to(folder).as_posix() for p in (folder / subdir).rglob("*") if p.is_file())
        if not resources:
            raise ValueError(f"Missing {subdir}")
        paths.extend(resources)
    return {p: digest(folder / p) for p in paths}


def check_download(doc, path):
    kind = {".zip": "windows", ".apk": "android"}[path.suffix.lower()]
    ref = doc["files"][kind]
    if path.stat().st_size != ref["size"] or digest(path) != ref["sha256"]:
        raise ValueError(f"Modified or incomplete download: {path.name}")
    print(f'OK {doc["tag"]} {kind}: {path.name}')


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    subs = cli.add_subparsers(dest="action", required=True)
    subs.add_parser("init")
    for action in ("sign-files", "verify-files", "sign-downloads"):
        subs.add_parser(action).add_argument("folder", type=Path)
    verify = subs.add_parser("verify")
    verify.add_argument("manifest", type=Path)
    verify.add_argument("downloads", type=Path, nargs="+")
    args = cli.parse_args()
    if args.action == "init":
        signing_key(True)
        print("Created Windows user-protected identity and release-ed25519.pub.")
        return
    if args.action == "verify":
        doc = checked_manifest(args.manifest, "zfr-downloads")
        for path in args.downloads:
            check_download(doc, path)
        return
    folder = args.folder.resolve(strict=True)
    release = json.loads((ROOT / "release.json").read_bytes())
    if args.action == "sign-downloads":
        paths = {k: folder / name for k, name in TARGETS.items()}
        doc = dict(format=1, kind="zfr-downloads", tag=release["tag"],
                   files={k: dict(size=p.stat().st_size, sha256=digest(p)) for k, p in paths.items()})
        # Never sign an old build or a renamed QA APK by mistake. Validate
        # without executing the ZIP, then re-check the bytes we are about to sign.
        ps = ["powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File"]
        subprocess.run([*ps, ROOT / "scripts/_verify_release.ps1", "-ZipPath", paths["windows"],
                        "-ExpectedSigned", "-LayoutOnly"], check=True)
        subprocess.run([*ps, ROOT / "scripts/_verify_android_package.ps1", "-ApkPath", paths["android"],
                        "-Require16K"], check=True)
        for p in paths.values():
            check_download(doc, p)
        write_signed(folder / DOWNLOADS, doc)
        verified = checked_manifest(folder / DOWNLOADS, "zfr-downloads")
        for p in paths.values():
            check_download(verified, p)
        page = Path(__file__).with_name("verify-download.html.in").read_text(encoding="utf8")
        for field, data in {"PUBLIC": public_key(), "MANIFEST": (folder / DOWNLOADS).read_bytes(),
                            "SIGNATURE": (folder / DOWNLOADS).with_suffix(".sig").read_bytes()}.items():
            page = page.replace(f"@@{field}@@", base64.b64encode(data).decode("ascii"))
        (folder / "verify-download.html").write_text(page, encoding="utf8")
        return
    if args.action == "sign-files":
        if json.loads((folder / "release.json").read_bytes()) != release:
            raise ValueError("Unexpected release.json")
        files = windows_files(folder, release)
        if files["zombie_farm_ipa/" + release["ipa"]["name"]] != release["ipa"]["sha256"]:
            raise ValueError("Unexpected bundled IPA.")
        write_signed(folder / WINDOWS, dict(format=1, kind="zfr-windows", tag=release["tag"], files=files))
    doc = checked_manifest(folder / WINDOWS, "zfr-windows")
    if doc["tag"] != release["tag"] or doc["files"] != windows_files(folder, release):
        raise ValueError("Windows files differ from signed manifest or release tag.")
    print(f'OK {doc["tag"]}: Ed25519, {len(doc["files"])} immutable files')


if __name__ == "__main__":
    try:
        main()
    except (InvalidSignature, ValueError, OSError, KeyError, subprocess.CalledProcessError) as error:
        sys.exit(f"Release verification failed: {error or type(error).__name__}")
