import importlib
import json
import os
import sys

channel = os.fdopen(os.dup(1), "w")
os.dup2(2, 1)


def send(message):
    channel.write(json.dumps(message) + "\n")
    channel.flush()


class Listener:
    def progress(self, downloaded, total):
        send({"downloaded": downloaded, "total": total})

    def log(self, message):
        send({"log": message})

    def cancelled(self):
        return False


try:
    module = importlib.import_module(sys.argv[1])
    getattr(module, sys.argv[2])(*json.load(sys.stdin), Listener())
    send({"done": True})
except Exception as error:
    send({"error": str(error)})
    sys.exit(1)
