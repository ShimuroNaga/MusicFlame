"""Puente entre YoutubeDownloader.kt y yt-dlp."""
import hashlib, io, json, os, shutil, sys, urllib.request, zipfile

def activate(folder):
    """Usa la versión de yt-dlp descargada en el teléfono, si existe."""
    if os.path.isdir(os.path.join(folder, "yt_dlp")) and folder not in sys.path:
        sys.path.insert(0, folder)
        for m in [m for m in sys.modules if m.split(".")[0] in ("yt_dlp", "yt_dlp_ejs")]:
            del sys.modules[m]

def _get(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return r.read()

def _wheel(name, version=None):
    url = f"https://pypi.org/pypi/{name}/{version}/json" if version else f"https://pypi.org/pypi/{name}/json"
    data = json.loads(_get(url))
    f = next(f for f in data["urls"] if f["filename"].endswith("py3-none-any.whl"))
    raw = _get(f["url"])
    if hashlib.sha256(raw).hexdigest() != f["digests"]["sha256"]:
        raise RuntimeError("Actualización dañada")
    return data["info"], raw

def update(folder):
    info, core = _wheel("yt-dlp")
    pin = next(r for r in info["requires_dist"] if r.startswith("yt-dlp-ejs=="))
    ejs = _wheel("yt-dlp-ejs", pin.split(";")[0].split("==")[1].strip())[1]
    tmp = folder + ".tmp"
    shutil.rmtree(tmp, ignore_errors=True)
    for raw in (core, ejs):
        zipfile.ZipFile(io.BytesIO(raw)).extractall(tmp)
    shutil.rmtree(folder, ignore_errors=True)
    os.rename(tmp, folder)
    sys.path[:] = [p for p in sys.path if p != folder]
    activate(folder)

def _base(qjs):
    return {"js_runtimes": {"quickjs": {"path": qjs}}, "socket_timeout": 20,
            "source_address": "0.0.0.0", "quiet": True, "noprogress": True}

def info(url, qjs, playlist):
    import yt_dlp
    opts = dict(_base(qjs), extract_flat="in_playlist", noplaylist=not playlist)
    with yt_dlp.YoutubeDL(opts) as y:
        return json.dumps(y.sanitize_info(y.extract_info(url, download=False)))

def download(url, out, qjs, client, cookies, max_minutes, listener):
    import yt_dlp
    def hook(d):
        total = d.get("total_bytes") or d.get("total_bytes_estimate")
        if total:
            listener.onProgress(float(d.get("downloaded_bytes", 0)) / total)
    opts = dict(_base(qjs), format="bestaudio[ext=m4a]", outtmpl=out, noplaylist=True,
                retries=5, fragment_retries=5, extractor_retries=3, updatetime=False,
                sleep_interval_requests=0.25, fixup="never", progress_hooks=[hook])
    if client:
        opts["extractor_args"] = {"youtube": {"player_client": [client]}}
    if cookies:
        opts["cookiefile"] = cookies
    if max_minutes > 0:
        opts["match_filter"] = yt_dlp.utils.match_filter_func(f"duration<={max_minutes * 60}")
    with yt_dlp.YoutubeDL(opts) as y:
        y.download([url])
