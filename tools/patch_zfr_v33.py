"""Port local Zombie Tag to v32, retaining its camera path for the two hosts."""

import argparse
import hashlib
import sys
import tempfile
from copy import copy
from io import BytesIO
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

from ipa_output import publish_build


IPA_DIR = Path(__file__).resolve().parents[1] / "zombie_farm_ipa"
BASE = IPA_DIR / "内置中文版·v32fix·开源免费.ipa"
OUTPUT = IPA_DIR / "内置中文版·v33fix·开源免费.ipa"
BASE_HASH = "ffbd9d7c7e73a0c5aab0ca3cd252d28e55272ac5f665ab3b4ecb6e2006c3ffea"
DONOR_HASH = "9311bbc9e9fc1e96a139bd58e381e3474f77855924d21779c4e51d1688033aad"
GAME = "Payload/ZFR.app/ZFR"
PORT = {
    GAME: "454cf6674da5010de2b34d2264ad984b8ce8293a18f6db0f97eca319e8208ba4",
    "Payload/ZFR.app/tagpillUp.png": "a90dcf4638d508f470c82654d27286998ca2b00308f629819b5282d47ed0724b",
    "Payload/ZFR.app/tagpillDn.png": "26b159026c732cf2926b359193e74c19ed4bfafbe5611a6e5a8ff33ce31d6388",
}
# Both complete inputs are pinned. Offsets below are relative to each Mach-O slice.
# Each pair identifies the captureNow method pointer and the imageWithScreenContents call.
CAMERA = (
    (0x4000, 0x1000, ((0x4154C4, "acec0f00", "30154c00"), (0xFD2C0, "5f560aeb", "c3090feb"))),
    (0x4B8000, 0x4B8000, ((0x35144C, "e9ad0b00", "30153f00"), (0xB95DC, "15f2e8eb", "36f3fae9"))),
)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def read_donor(path):
    with ZipFile(path) as archive:
        if GAME in archive.namelist():
            return path.read_bytes()
        ipa, = (e for e in archive.infolist() if e.filename.lower().endswith(".ipa"))
        return archive.read(ipa)


def restore_game_camera(base, contributed):
    game = bytearray(contributed)
    for base_start, donor_start, sites in CAMERA:
        for offset, base_word, donor_word in sites:
            original = base[base_start + offset:base_start + offset + 4]
            location = slice(donor_start + offset, donor_start + offset + 4)
            if original.hex() != base_word or game[location].hex() != donor_word:
                raise ValueError(f"unexpected camera bytes at slice offset {offset:#x}")
            game[location] = original
    return bytes(game)


def build(base, donor, output):
    source = base.read_bytes()
    if digest(source) != BASE_HASH or digest(donor) != DONOR_HASH:
        raise ValueError("unexpected base or donor IPA SHA-256")
    with ZipFile(BytesIO(source)) as original, ZipFile(BytesIO(donor)) as contributed:
        payload = {name: contributed.read(name) for name in PORT}
        if any(digest(data) != PORT[name] for name, data in payload.items()):
            raise ValueError("unexpected contributed member")
        payload[GAME] = restore_game_camera(original.read(GAME), payload[GAME])
        additions = [name for name in PORT if name != GAME]
        names = original.namelist() + additions
        with tempfile.TemporaryDirectory(dir=output.parent) as temp:
            candidate = Path(temp) / "v33.ipa"
            with ZipFile(candidate, "w") as result:
                result.comment = original.comment
                for name in names:
                    source_zip = contributed if name in additions else original
                    entry = copy(source_zip.getinfo(name))
                    data = payload[name] if name in payload else original.read(name)
                    result.writestr(entry, data, compress_type=ZIP_STORED if entry.is_dir() else ZIP_DEFLATED,
                                    compresslevel=None if entry.is_dir() else 6)
            with ZipFile(candidate) as result:
                if result.namelist() != names or any(
                    result.read(name) != (payload[name] if name in payload else original.read(name))
                    for name in names
                ):
                    raise ValueError("v33 IPA member verification failed")
            report = {
                "base_sha256": BASE_HASH, "contributed_ipa_sha256": DONOR_HASH,
                "contributed_members_sha256": PORT,
                "game_after_restoring_both_v32_camera_paths_sha256": digest(payload[GAME]),
                "unchanged_base_members": len(names) - len(PORT),
                "output": {"size": candidate.stat().st_size, "sha256": digest(candidate.read_bytes())},
            }
            publish_build(candidate, output, report)
            print(output, report["output"], sep="\n")


if __name__ == "__main__":
    sys.stdout.reconfigure(errors="backslashreplace")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("donor", type=Path, help="original player APK or its embedded IPA")
    parser.add_argument("--base", type=Path, default=BASE)
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    build(args.base, read_donor(args.donor), args.output)
