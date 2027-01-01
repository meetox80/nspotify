import { describe, expect, test } from "bun:test";
import { gzipSync } from "node:zlib";
import { chunk, mapInBatches } from "../../app/src/main/assets/bridge/background/util/batches.js";
import { fromBase64, randomHex, readJson } from "../../app/src/main/assets/bridge/background/util/bytes.js";
import { Cell } from "../../app/src/main/assets/bridge/background/util/cell.js";
import { Emitter } from "../../app/src/main/assets/bridge/background/util/emitter.js";
import {
  BridgeError,
  HttpError,
  NotReadyError,
  RateLimitedError,
  SessionExpiredError,
  isGone,
} from "../../app/src/main/assets/bridge/background/util/errors.js";
import { LruCache } from "../../app/src/main/assets/bridge/background/util/lru.js";

describe("Cell", () => {
  test("resolves immediately when a value is present", async () => {
    expect(await new Cell("value").ready(10, "never")).toBe("value");
  });

  test("wakes every waiter when a value arrives", async () => {
    const cell = new Cell();
    const waiters = [cell.ready(1000, "never"), cell.ready(1000, "never")];
    cell.set("late");
    expect(await Promise.all(waiters)).toEqual(["late", "late"]);
    expect(cell.value).toBe("late");
  });

  test("rejects with NotReadyError after the timeout", async () => {
    const error = await new Cell().ready(5, "Not yet").catch((failure) => failure);
    expect(error).toBeInstanceOf(NotReadyError);
    expect(error.message).toBe("Not yet");
  });

  test("becomes pending again after clear", async () => {
    const cell = new Cell("value");
    cell.clear();
    expect(cell.value).toBeNull();
    await expect(cell.ready(5, "cleared")).rejects.toThrow("cleared");
  });

  test("ignores falsy values when waking waiters", async () => {
    const cell = new Cell();
    const waiter = cell.ready(20, "still pending");
    cell.set("");
    await expect(waiter).rejects.toThrow("still pending");
  });
});

describe("LruCache", () => {
  test("evicts the least recently used entry", () => {
    const cache = new LruCache(2);
    cache.set("a", 1).set("b", 2);
    expect(cache.get("a")).toBe(1);
    cache.set("c", 3);
    expect(cache.has("b")).toBe(false);
    expect(cache.has("a")).toBe(true);
    expect(cache.has("c")).toBe(true);
  });

  test("overwriting refreshes recency without growing", () => {
    const cache = new LruCache(2);
    cache.set("a", 1).set("b", 2).set("a", 10).set("c", 3);
    expect(cache.get("a")).toBe(10);
    expect(cache.has("b")).toBe(false);
  });

  test("returns undefined for missing keys", () => {
    expect(new LruCache(1).get("missing")).toBeUndefined();
  });
});

describe("Emitter", () => {
  test("awaits listeners in registration order", async () => {
    const emitter = new Emitter();
    const order = [];
    emitter.on("tick", async (value) => {
      await Promise.resolve();
      order.push(`first ${value}`);
    });
    emitter.on("tick", (value) => order.push(`second ${value}`));
    await emitter.emit("tick", 1);
    expect(order).toEqual(["first 1", "second 1"]);
  });

  test("stops notifying a listener after it unsubscribes", async () => {
    const emitter = new Emitter();
    const seen = [];
    const off = emitter.on("tick", (value) => seen.push(value));
    await emitter.emit("tick", 1);
    off();
    await emitter.emit("tick", 2);
    expect(seen).toEqual([1]);
  });

  test("propagates listener failures to the emitter", async () => {
    const emitter = new Emitter();
    emitter.on("tick", () => {
      throw new Error("broken listener");
    });
    await expect(emitter.emit("tick")).rejects.toThrow("broken listener");
  });

  test("emitting without listeners is a no-op", async () => {
    await new Emitter().emit("nothing");
  });
});

describe("batches", () => {
  test("chunk splits a list into bounded parts", () => {
    expect(chunk([1, 2, 3, 4, 5], 2)).toEqual([[1, 2], [3, 4], [5]]);
    expect(chunk([], 3)).toEqual([]);
  });

  test("mapInBatches keeps order and bounds concurrency", async () => {
    let running = 0;
    let peak = 0;
    const results = await mapInBatches([1, 2, 3, 4, 5, 6, 7], 3, async (value) => {
      running++;
      peak = Math.max(peak, running);
      await new Promise((resolve) => setTimeout(resolve, 2));
      running--;
      return value * 2;
    });
    expect(results).toEqual([2, 4, 6, 8, 10, 12, 14]);
    expect(peak).toBe(3);
  });
});

describe("bytes", () => {
  test("readJson parses plain JSON split across chunks", async () => {
    const bytes = new TextEncoder().encode('{"device":{"device_id":"abc"}}');
    expect(await readJson([bytes.slice(0, 7), bytes.slice(7)])).toEqual({ device: { device_id: "abc" } });
  });

  test("readJson inflates gzip bodies", async () => {
    const compressed = gzipSync(JSON.stringify({ cluster: { active_device_id: "x" } }));
    expect(await readJson([compressed])).toEqual({ cluster: { active_device_id: "x" } });
  });

  test("readJson accepts ArrayBuffers", async () => {
    const compressed = gzipSync('{"a":1}');
    const buffer = compressed.buffer.slice(compressed.byteOffset, compressed.byteOffset + compressed.length);
    expect(await readJson([buffer])).toEqual({ a: 1 });
  });

  test("fromBase64 decodes binary payloads", () => {
    expect([...fromBase64(btoa(String.fromCharCode(1, 2, 255)))]).toEqual([1, 2, 255]);
  });

  test("randomHex produces lowercase hex of the requested size", () => {
    expect(randomHex(20)).toMatch(/^[0-9a-f]{40}$/);
    expect(randomHex(20)).not.toBe(randomHex(20));
  });
});

describe("errors", () => {
  test("carry their class name and exact user-facing text", () => {
    expect(new BridgeError("x").name).toBe("BridgeError");
    expect(new NotReadyError("x").name).toBe("NotReadyError");
    expect(new HttpError(500).message).toBe("Spotify returned 500");
    expect(new SessionExpiredError().message).toBe("Session expired, reconnecting");
    expect(new RateLimitedError().message).toBe("Spotify is rate limiting. Try again in a moment.");
  });

  test("status-bearing errors expose their status", () => {
    expect(new SessionExpiredError().status).toBe(401);
    expect(new RateLimitedError().status).toBe(429);
  });

  test("isGone recognises only 404 and 410 http errors", () => {
    expect(isGone(new HttpError(404))).toBe(true);
    expect(isGone(new HttpError(410))).toBe(true);
    expect(isGone(new HttpError(500))).toBe(false);
    expect(isGone(Object.assign(new Error("x"), { status: 404 }))).toBe(false);
  });
});
