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


def fetch(title, artists, album, seconds, explicit, target, runtime, listener):
    names = json.loads(artists)
    song = Song.from_missing_data(
        name=title,
        artists=names,
        artist=names[0],
        album_name=album,
        duration=seconds,
        explicit=explicit,
    )

    def progress(status):
        total = status.get("total_bytes") or status.get("total_bytes_estimate")
        if total:
            listener.progress(status.get("downloaded_bytes", 0) / total)

    options = {
        "format": "bestaudio[ext=m4a]",
        "outtmpl": target,
        "noplaylist": True,
        "overwrites": True,
        "quiet": True,
        "no_warnings": True,
        "noprogress": True,
        "cachedir": False,
        "progress_hooks": [progress],
        "js_runtimes": {"quickjs": {"path": runtime}},
    }
    matcher = Matcher()
    failure = LookupError("No match on YouTube Music")
    for _ in range(CANDIDATES):
        url = matcher.search(song)
        if not url:
            break
        for _ in range(ATTEMPTS):
            try:
                with YoutubeDL(options) as downloader:
                    downloader.download([url])
                if os.path.isfile(target):
                    return
                failure = FileNotFoundError("Nothing was downloaded")
            except Exception as error:
                if listener.cancelled() or "not a bot" in str(error):
                    raise
                failure = error
        matcher.rejected.add(url)
    raise failure
