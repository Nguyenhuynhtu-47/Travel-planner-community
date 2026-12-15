#!/usr/bin/env python3
"""Prepare an owner-provided key and verify the actual APK before publishing."""
import base64
import hashlib
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path


def env(name, value):
    if "\n" in value or "\r" in value:
        raise RuntimeError("Unexpected multiline environment value")
    with open(os.environ["GITHUB_ENV"], "a", encoding="utf-8") as stream:
        stream.write(f"{name}={value}\n")


def fingerprint():
    value = os.environ.get("CERT_SHA256", "").replace(":", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", value):
        raise RuntimeError("Configure the stable Android certificate SHA-256 fingerprint")
    return value


def prepare():
    names = ("ANDROID_KEYSTORE_BASE64", "ANDROID_KEYSTORE_PASSWORD", "ANDROID_KEY_ALIAS", "ANDROID_KEY_PASSWORD")
    present = [bool(os.environ.get(name)) for name in names]
    official = os.environ["OPERATION"] == "release"
    if any(present) and not all(present):
        raise RuntimeError("Configure all four signing secrets or none")
    if official and (not all(present) or os.environ.get("SIGNING_VERIFIED") != "true"):
        raise RuntimeError("Public release blocked: owner signing verification and all signing secrets required")
    minimum = os.environ.get("ANDROID_MIN_VERSION_CODE", "")
    if official and (not minimum.isdigit() or int(os.environ["APP_VERSION_CODE"]) <= int(minimum)):
        raise RuntimeError("Increase pubspec versionCode above the owner's existing distributed APK version")
    if all(present):
        fingerprint()
        path = Path(os.environ["RUNNER_TEMP"]) / "travel-planner-release.jks"
        with path.open("xb") as stream:
            stream.write(base64.b64decode(os.environ[names[0]], validate=True))
        path.chmod(0o600)
        env("ANDROID_KEYSTORE_PATH", str(path))
        env("SIGNING_KIND", "signed")
    else:
        env("SIGNING_KIND", "internal-debug")
    env("TP_REQUIRE_RELEASE_SIGNING", str(official).lower())


def package():
    apk = Path("source/Travel_Planner/frontend/mobile/build/app/outputs/flutter-apk/app-release.apk")
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
    result = subprocess.run([str(tools / "apksigner"), "verify", "--verbose", "--print-certs", str(apk)],
                            capture_output=True, text=True, check=True)
    certs = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)", result.stdout)
    if len(certs) != 1:
        raise RuntimeError("Expected exactly one verified APK signer")
    kind = os.environ["SIGNING_KIND"]
    if kind == "signed" and certs[0].lower() != fingerprint():
        raise RuntimeError("APK certificate differs from the owner-approved release certificate")
    if os.environ["OPERATION"] == "release" and kind != "signed":
        raise RuntimeError("Debug-signed APK cannot be published")
    if os.environ["OPERATION"] == "release" and re.search(r"certificate DN:.*CN=Android Debug", result.stdout, re.I):
        raise RuntimeError("The supplied stable key is an Android debug certificate, not a production signing key")
    result = subprocess.run([str(tools / "aapt"), "dump", "badging", str(apk)],
                            capture_output=True, text=True, check=True)
    match = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", result.stdout)
    if not match or match.groups() != ("com.example.mobile", os.environ["APP_VERSION_CODE"], os.environ["APP_VERSION"]):
        raise RuntimeError("APK package/version does not match the verified source pubspec")
    minimum = os.environ.get("ANDROID_MIN_VERSION_CODE", "")
    if os.environ["OPERATION"] == "release" and (not minimum.isdigit() or int(match[2]) <= int(minimum)):
        raise RuntimeError("Official APK versionCode must exceed configured ANDROID_MIN_VERSION_CODE")
    delivery = Path("delivery")
    delivery.mkdir()
    name = f"travel-planner-{match[3]}+{match[2]}-{kind}-{os.environ['TARGET_SHA'][:12]}.apk"
    destination = delivery / name
    shutil.copyfile(apk, destination)
    digest = hashlib.sha256(destination.read_bytes()).hexdigest()
    (delivery / "SHA256SUMS").write_text(f"{digest}  {name}\n", encoding="utf-8")
    print("APK signature, application ID and version verified; versioned artifact and checksum prepared.")


if __name__ == "__main__":
    try:
        {"prepare": prepare, "package": package}[sys.argv[1]]()
    except (RuntimeError, ValueError, KeyError, OSError, subprocess.CalledProcessError):
        print("::error::Android signing/package validation failed; check owner configuration and version requirements.", file=sys.stderr)
        sys.exit(1)
