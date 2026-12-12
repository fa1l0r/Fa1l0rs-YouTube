"""Android APK Signature Scheme v2, one RSA PKCS#1 SHA256 signer (minSdk 31).
The signing key never leaves the owner's Windows account.
"""
import base64, hashlib, struct, subprocess, sys
from pathlib import Path
from zipfile import ZipFile

def i(n): return struct.pack('<I',n)
def q(n): return struct.pack('<Q',n)
def lp(b): return i(len(b))+b
def sha(data): return hashlib.sha256(data).digest()

src=Path('aligned.apk').read_bytes()
e=src.rfind(b'PK\x05\x06')
assert e>0 and e+22+int.from_bytes(src[e+20:e+22],'little')==len(src)
cd=int.from_bytes(src[e+16:e+20],'little')
assert src[cd:cd+4]==b'PK\x01\x02' and src[cd-16:cd]!=b'APK Sig Block 42'
with ZipFile('aligned.apk') as z:
    assert z.testzip() is None
parts=[]
size=1024**2
for region in (src[:cd],src[cd:e],src[e:]):
    for off in range(0,len(region),size):
        chunk=region[off:off+size]
        parts.append(sha(b'\xa5'+lp(chunk)))
digest=sha(b'\x5a'+i(len(parts))+b''.join(parts))
cert=base64.b64decode(Path('release/cert.b64').read_text())
assert sha(cert).hex()=='ea961601fb95c6a41ac37b0ac311ab7423177a8d8e65df6f43c4a305e47763f3'
pub=subprocess.check_output(['openssl','x509','-inform','DER','-pubkey','-noout'],input=cert)
spki=subprocess.check_output(['openssl','pkey','-pubin','-outform','DER'],input=pub)
alg=i(0x0103)
signed=lp(lp(alg+lp(digest)))+lp(lp(cert))+lp(b'')
print('APK_CONTENT_SHA256='+digest.hex())
print('TV_SIGN_SHA256='+base64.b64encode(sha(signed)).decode())
if len(sys.argv)>1:
    signature=base64.b64decode(Path('release/signature.b64').read_text())
    assert len(signature)==384
    signer=lp(signed)+lp(lp(alg+lp(signature)))+lp(spki)
    payload=i(0x7109871a)+lp(lp(signer))
    pair=q(len(payload))+payload
    length=q(len(pair)+24)
    block=length+pair+length+b'APK Sig Block 42'
    Path(sys.argv[1]).write_bytes(src[:cd]+block+src[cd:e+16]+i(cd+len(block))+src[e+20:])
