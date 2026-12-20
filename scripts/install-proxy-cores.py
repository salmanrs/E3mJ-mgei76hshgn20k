"""Get pinned Android command-line releases used by Nora's optional proxy cores."""
import argparse
import gzip
import hashlib
import shutil
import tarfile
import zipfile
from pathlib import Path
from urllib.request import urlretrieve

PROJECT = Path(__file__).resolve().parents[1]
HIDDIFY_VERSION = "v6.1.0"
HIDDIFY_SHA256 = "ad4b49ef95fd643f8fc4a3baac59cf50bcb5451e1d3943438843ee7bf95142eb"
BASE_URL = "https://github.com/"
RELEASES = (
    ("arm64-v8a", "mihomo", "MetaCubeX/mihomo", "v1.19.32", "mihomo-android-arm64-v8-v1.19.32.gz",
     "42b1f2be8702484d3ae6238daab392622f54bd0d264966700f1f28f52596e326"),
    ("armeabi-v7a", "mihomo", "MetaCubeX/mihomo", "v1.19.32", "mihomo-android-armv7-v1.19.32.gz",
     "cbac13a26ab77ce80871a064783a02246a856a20ab7435fe301fa1665e99acf4"),
    ("arm64-v8a", "sing_box", "SagerNet/sing-box", "v1.14.1", "sing-box-1.14.1-android-arm64.tar.gz",
     "34e2373cfcdd17ef3a0cac13d7f9f971e206257413a9f7b1da63ea02bcf88aab"),
    ("armeabi-v7a", "sing_box", "SagerNet/sing-box", "v1.14.1", "sing-box-1.14.1-android-arm.tar.gz",
     "3484170da8102ef4225ac38da29586068c70d1520158d18416d150f92873ba2a"),
    ("arm64-v8a", "dnstt", "Mygod/dnstt-plugin-android", "v0.0.1", "app-arm64-v8a-release.apk",
     "c526953cd5df7d7bfa35d8653b97e23c26f61a24a9cb17a5fca8a60cabb37997"),
    ("armeabi-v7a", "dnstt", "Mygod/dnstt-plugin-android", "v0.0.1", "app-armeabi-v7a-release.apk",
     "f6e99840a44cfbb455b04961102003b0e904b9a268cecf7169bbb5f692418b73"),
    ("arm64-v8a", "slipstream", "dnstt-xyz/dnstt_xyz_app", "v2.2.0", "DNSTT-Client-v2.2.0-Android-arm64-v8a.apk",
     "dd123e71c24cbe4968e910bbe70bf42fb9f0ea8459e198bff93a1e685ddfdc46"),
    ("arm64-v8a", "masterdns", "masterking32/MasterDnsVPN", "v2026.11.18.210322-7198b45",
     "MasterDnsVPN_Client_Termux_ARM64.tar.gz", "07ade03c8a1ffbb96b7ca39e388b8ba0d089b06846654c77495709874798af77"),
    ("armeabi-v7a", "masterdns", "masterking32/MasterDnsVPN", "v2026.11.18.210322-7198b45",
     "MasterDnsVPN_Client_Termux_ARMV7.tar.gz", "81ee3532be3c0b7784f7f063fd6d363409f254421a05fd41310f3dda44bfe57f"),
)


def fetch_archive(directory: Path, repo: str, version: str, filename: str, expected: str) -> Path:
    archive = directory / filename
    if not archive.exists():
        download = archive.with_suffix(".download")
        urlretrieve(f"{BASE_URL}{repo}/releases/download/{version}/{filename}", download)
        download.replace(archive)
    with archive.open("rb") as file:
        if hashlib.file_digest(file, "sha256").hexdigest() != expected:
            raise ValueError(f"Unexpected SHA-256 for {archive.name}")
    return archive


def install_hiddify(archives: Path) -> None:
    archive = fetch_archive(archives, "hiddify/hiddify-core", HIDDIFY_VERSION,
                            "hiddify-lib-android.tar.gz", HIDDIFY_SHA256)
    output = PROJECT / "app" / "libs" / "hiddify-core.aar"
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_suffix(".tmp")
    with tarfile.open(archive, "r:gz") as package:
        member = next(item for item in package if item.isfile() and Path(item.name).name == "hiddify-core.aar")
        with package.extractfile(member) as source, temporary.open("wb") as target:
            shutil.copyfileobj(source, target)
    with zipfile.ZipFile(temporary) as library:
        for abi in ("arm64-v8a", "armeabi-v7a"):
            library.getinfo(f"jni/{abi}/libhiddifycore.so")
    temporary.replace(output)
    print(f"Hiddify {HIDDIFY_VERSION} ARM64 and ARMv7")


def extract(archive: Path, output: Path) -> None:
    temporary = output.with_suffix(".tmp")
    if archive.suffix == ".apk":
        binary_name = "libslipstream_client.so" if output.stem.endswith("slipstream") else "libdnstt.so"
        member = f"lib/{output.parent.name}/{binary_name}"
        with zipfile.ZipFile(archive) as apk, apk.open(member) as source, temporary.open("wb") as target:
            shutil.copyfileobj(source, target)
    elif archive.name.endswith(".tar.gz"):
        with tarfile.open(archive, "r:gz") as tar:
            binary = next(
                item for item in tar
                if item.isfile() and (
                    item.name.endswith("/sing-box")
                    or Path(item.name).name.startswith("MasterDnsVPN_Client_Termux_")
                )
            )
            with tar.extractfile(binary) as source, temporary.open("wb") as target:
                shutil.copyfileobj(source, target)
    else:
        with gzip.open(archive, "rb") as source, temporary.open("wb") as target:
            shutil.copyfileobj(source, target)
    with temporary.open("rb") as binary:
        if binary.read(4) != b"\x7fELF":
            raise ValueError(f"Archive does not contain an ELF file: {archive.name}")
    temporary.chmod(0o755)
    temporary.replace(output)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archives", type=Path, default=PROJECT / ".build" / "proxy-core-archives")
    args = parser.parse_args()
    args.archives.mkdir(parents=True, exist_ok=True)
    for abi, core, repo, version, filename, expected in RELEASES:
        archive = fetch_archive(args.archives, repo, version, filename, expected)
        output = PROJECT / "app" / "src" / "main" / "jniLibs" / abi / f"libnora_{core}.so"
        output.parent.mkdir(parents=True, exist_ok=True)
        extract(archive, output)
        print(f"{core} {version} {abi}")
    install_hiddify(args.archives)


if __name__ == "__main__":
    main()
