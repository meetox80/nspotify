class SpotifyError(Exception):
    pass


class SpotifyClient:
    def __init__(self):
        raise SpotifyError("Spotify metadata comes from the app")
