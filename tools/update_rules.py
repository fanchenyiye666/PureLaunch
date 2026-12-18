"""Regenerate the reviewed offline subset from the pinned MIT source (Python 3.10+)."""
from pathlib import Path
import io, re, sys, urllib.request, zipfile

REV = "345470dac5b0f053cfa7733a93a8fc5858baed67"
ROOT = Path(__file__).resolve().parents[1] / "app/src/main/assets"
data = (Path(sys.argv[1]).read_bytes() if len(sys.argv) > 1 else
        urllib.request.urlopen(f"https://codeload.github.com/v2fly/domain-list-community/zip/{REV}",timeout=30).read())
z = zipfile.ZipFile(io.BytesIO(data))
if z.comment.decode() != REV:
    raise ValueError("Unexpected archive revision")
prefix = z.namelist()[0].split("/")[0] + "/"
ROOT.mkdir(parents=True, exist_ok=True)
(ROOT / "LICENSE-domain-list.txt").write_bytes(z.read(prefix+"LICENSE"))
# Explicit SDKs + ad-labelled host names only. Do not take the entire category
# (push, crash logging, shared service names and 51y5.net are also present).
keep = set("""applovin.com applvn.com unityads.unity3d.com adcolony.com
sigmob.com sigmob.cn gdtimg.com ugdtimg.com pgdt.gtimg.cn pangle.cn
csjplatform.com byteadverts.com shoppingads.cn tencentads.com
adkwai.com adbkwai.com adukwai.com cupid.iqiyi.com
afp.iqiyi.com afd.baidu.com afdconf.baidu.com youdaoads.com
cpro.baidustatic.com tns.simba.taobao.com beizi.biz
inner-active.mobi mopub.com admob.com adview.cn iadmat.nosdn.127.net
iadmatapk.nosdn.127.net admusicpic.music.126.net iadmusicmat.music.126.net
iadmusicmatvideo.music.126.net""".split())
pattern = re.compile(r"^(?:ads?\d*|adv|adx|adimg|adbox|adsmind|adscdn|adnet|adview|adsview\d*|adservice|adserver|admob|adclick|adunion|adse|admaster|admusicpic|ads-union|adsfile|mobads[\w-]*|pglstatp[\w-]*|pangolin[\w-]*|panplayable[\w-]*|doubleclick|googleads|splash|adash[\w-]*|c-adash|h-adash[\w-]*)\.")
picked = set()
for path in z.namelist():
    if not path.startswith(prefix+"data/"): continue
    category = path.split("/")[-1] in ("category-ads","category-ads-all")
    for line in z.read(path).decode().splitlines():
        row = line.partition("#")[0].split()
        if not row or (not category and "@ads" not in row): continue
        domain = row[0].removeprefix("domain:").lower()
        if not re.fullmatch(r"(?:[0-9a-z-]+\.)+[a-z]{2,}", domain): continue
        if domain in keep or pattern.match(domain): picked.add(domain)
if len(picked) < 80: raise ValueError("Unexpected source layout")
(ROOT/"hosts.txt").write_text("\n".join(sorted(picked))+"\n", encoding="ascii",newline="\n")
print(len(picked))
