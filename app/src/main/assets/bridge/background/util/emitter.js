export class Emitter {
  #listeners = new Map();

  on(type, listener) {
    const listeners = this.#listeners.get(type) ?? new Set();
    listeners.add(listener);
    this.#listeners.set(type, listeners);
    return () => listeners.delete(listener);
  }

  async emit(type, payload) {
    for (const listener of [...(this.#listeners.get(type) ?? [])]) await listener(payload);
  }
}
