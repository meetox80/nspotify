import json
import os

import pykakasi
from pykakasi.properties import Configurations

Configurations.data_path = os.path.join(os.path.dirname(pykakasi.__file__), "data")

from spotdl.providers.audio.ytmusic import YouTubeMusic
from spotdl.types.song import Song
from yt_dlp import YoutubeDL

CANDIDATES = 4
ATTEMPTS = 2


class Matcher(YouTubeMusic):
    def __init__(self):
        super().__init__()
        self.rejected = set()

    def get_results(self, *args, **kwargs):
        results = super().get_results(*args, **kwargs)
        return [result for result in results if result.url not in self.rejected]


class Log:
    def __init__(self, listener):
        self.listener = listener

    def debug(self, message):
        if not message.startswith("[debug] "):
            self.listener.log(message)

    def info(self, message):
        self.listener.log(message)

    def warning(self, message):
        self.listener.log("Warning: " + message)

    def error(self, message):
        self.listener.log("Error: " + message)


def js_runtimes(directory):
    deno = os.path.join(directory, "deno")
    if os.path.isfile(deno):
        return {"deno": {"path": deno}}
    return {"quickjs": {"path": os.path.join(directory, "libqjs.so")}}


def fetch(title, artists, album, seconds, explicit, target, runtimes, listener):
    names = json.loads(artists)
    song = Song.from_missing_data(
        name=title,
        artists=names,
        artist=names[0],
        album_name=album,
        duration=seconds,
        explicit=explicit,
    )
    listener.log(f"Searching YouTube Music for {names[0]} - {title}")

    def progress(status):
        total = status.get("total_bytes") or status.get("total_bytes_estimate")
        if total:
            listener.progress(int(status.get("downloaded_bytes") or 0), int(total))

    options = {
        "format": "bestaudio[ext=m4a]",
        "outtmpl": target,
        "noplaylist": True,
        "overwrites": True,
        "quiet": True,
        "no_warnings": False,
        "noprogress": True,
        "cachedir": False,
        "logger": Log(listener),
        "progress_hooks": [progress],
        "js_runtimes": js_runtimes(runtimes),
    }
    matcher = Matcher()
    failure = LookupError("No match on YouTube Music")
    for candidate in range(CANDIDATES):
        url = matcher.search(song)
        if not url:
            listener.log("No more matches on YouTube Music")
            break
        listener.log(f"Match {candidate + 1}: {url}")
        for attempt in range(ATTEMPTS):
            try:
                with YoutubeDL(options) as downloader:
                    downloader.download([url])
                if os.path.isfile(target):
                    return
                failure = FileNotFoundError("Nothing was downloaded")
                listener.log("Nothing was downloaded")
            except Exception as error:
                if listener.cancelled() or "not a bot" in str(error):
                    raise
                failure = error
                listener.log(f"Attempt {attempt + 1} failed: {error}")
        matcher.rejected.add(url)
    raise failure
