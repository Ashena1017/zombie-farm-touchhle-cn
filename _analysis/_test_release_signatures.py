"""Offline smoke and negative tests on a disposable copy of a verified build."""
import argparse
from contextlib import contextmanager
import json
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
import release_signatures as signing


@contextmanager
def changed(path):
    with path.open("r+b") as stream:
        old = stream.read(1)
        stream.seek(0)
        stream.write(bytes([old[0] ^ 1]))
    try:
        yield
    finally:
        with path.open("r+b") as stream:
            stream.write(old)


def check_package(folder):
    return subprocess.run([folder / "游戏管理.exe", "--check-package"], cwd=folder, timeout=70,
                          stdout=subprocess.PIPE, stderr=subprocess.PIPE).returncode == 0


def rows(folder):
    raw = subprocess.check_output([folder / "游戏管理.exe", "--integrity-json"], cwd=folder, timeout=30)
    return json.loads(raw)


def windows(folder):
    assert check_package(folder)
    assert all(row["State"] == "ok" for row in rows(folder))
    assert not (folder / "compat/WinForms.ps1").exists()
    for name in ("游戏管理.exe", "GameManager.ps1", "ManagerWorker.ps1",
                 "touchHLE/touchHLE.exe"):
        blob = (folder / name).read_bytes()
        for flag in (b"ZFR_MANAGER_NO_NOTICE", b"ZFR_MANAGER_IPA_CHECKED", b"ZFR_ALLOW_ANY_IPA"):
            assert flag not in blob, (name, flag)
    print("PASS startup and production flags")
    for name in ("release-files.json", "release-files.sig", "GameManager.ps1", "ManagerWorker.ps1",
                 "GameOutput.cs", "release.json", "touchHLE/touchHLE.exe"):
        with changed(folder / name):
            assert not check_package(folder), name
        print("PASS rejected change", name)
    with changed(folder / "MSVCP140.dll"):
        # Avoid loading a damaged DLL. Verify its hash from the trusted checkout.
        assert signing.digest(folder / "MSVCP140.dll") != json.loads((folder / signing.WINDOWS).read_bytes())["files"]["MSVCP140.dll"]
    extra = folder / "RepositoryPaths.ps1"
    extra.write_text("# unexpected development file", encoding="utf8")
    assert not check_package(folder)
    extra.unlink()
    ipa = next((folder / "zombie_farm_ipa").glob("*.ipa"))
    shutil.copyfile(ipa, ipa.with_name("player.ipa"))
    with (folder / "touchHLE/touchHLE_options.txt").open("ab") as stream:
        stream.write(b"\r\n")
    (folder / "touchHLE/touchHLE_sandbox/player.txt").write_bytes(b"test")
    assert check_package(folder)
    print("PASS custom IPA, preferences and save allowed")
    with changed(ipa):
        assert [(r["Name"], r["State"]) for r in rows(folder) if r["State"] != "ok"] == [("内置游戏 IPA", "bad")]
    ipa.rename(ipa.with_suffix(".offline"))
    assert [(r["Name"], r["State"]) for r in rows(folder) if r["State"] != "ok"] == [("内置游戏 IPA", "missing")]
    print("PASS bundled IPA changed and missing despite identical extra IPA")


def browser(folder, tmp):
    from playwright.sync_api import sync_playwright
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="msedge", headless=True)
        page = browser.new_page(viewport={"width": 412, "height": 736}, offline=True)
        page.goto((folder / "verify-download.html").as_uri())
        page.wait_for_selector("#package:enabled", timeout=5000)
        for name in signing.TARGETS.values():
            original = folder / name
            copy = tmp / ("renamed" + original.suffix)
            shutil.copyfile(original, copy)
            page.set_input_files("#package", copy)
            page.wait_for_selector("#result.ok", timeout=10000)
            print("PASS offline", page.locator("#result").inner_text())
            page.set_input_files("#package", [])
            with changed(copy):
                page.set_input_files("#package", copy)
                page.wait_for_selector("#result.bad", timeout=10000)
                assert "内容" in page.locator("#result").inner_text()
                print("PASS browser rejected same-size edit", name)
        browser.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--browser", action="store_true")
    args = parser.parse_args()
    folder = args.folder.resolve()
    manifest = signing.checked_manifest(folder / signing.DOWNLOADS, "zfr-downloads")
    for name in signing.TARGETS.values():
        signing.check_download(manifest, folder / name)
    with TemporaryDirectory(prefix="zf-signed-") as temp:
        tmp = Path(temp)
        with zipfile.ZipFile(folder / signing.TARGETS["windows"]) as archive:
            archive.extractall(tmp)
        windows(tmp / "zombie-farm-windows-x64")
        if args.browser:
            browser(folder, tmp)


if __name__ == "__main__":
    main()
