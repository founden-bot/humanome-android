#!/usr/bin/env python3
"""sign.py <app-release.aab> <signed.aab> : signs a bundle for Google Play with the company's upload key (both Android apps use
it). The key is a company file and its password a saved sign-in; both are read for this one signature and kept nowhere."""
import json, os, shutil, subprocess, sys, tempfile, urllib.request
HOME, KEY = f"{os.environ['FOUNDEN_BACKEND_URL']}/enterprise/companies/{os.environ['FOUNDEN_COMPANY_ID']}", "6b2a90334dc780dc25c21fa9"
read = lambda path: urllib.request.urlopen(urllib.request.Request(HOME + path, headers={"Authorization": "Bearer " + os.environ["FOUNDEN_API_TOKEN"]}), timeout=60).read()
saved = json.loads(read("/accounts?site=humanome.co"))["accounts"]
password = next(a["password"] for a in saved if any(l.startswith("android-upload-key") for l in a["logins"]))
tool = shutil.which("jarsigner", path="/opt/homebrew/opt/openjdk/bin:" + os.environ["PATH"])
with tempfile.TemporaryDirectory() as box:
    key = os.path.join(box, "key.p12"); open(key, "wb").write(read(f"/files/{KEY}/file"))
    shutil.copy(sys.argv[1], sys.argv[2])
    said = subprocess.run([tool, "-keystore", key, "-storetype", "PKCS12", "-storepass:env", "PW", "-sigalg", "SHA256withRSA", "-digestalg", "SHA-256", sys.argv[2], "upload"], env={**os.environ, "PW": password}, capture_output=True, text=True)
    if said.returncode: os.remove(sys.argv[2]); sys.exit(said.stdout.replace(password, "***")[-600:])
print(subprocess.run([tool, "-verify", sys.argv[2]], capture_output=True, text=True).stdout.strip().splitlines()[0], os.path.getsize(sys.argv[2]), "bytes")
