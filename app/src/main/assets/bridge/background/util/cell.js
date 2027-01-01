import { NotReadyError } from "./errors.js";

export class Cell {
  #value;
  #waiters = new Set();

  constructor(value = null) {
    this.#value = value;
  }

  get value() {
    return this.#value;
  }

  set(value) {
    this.#value = value;
    if (!value) return;
    const waiters = [...this.#waiters];
    this.#waiters.clear();
    for (const wake of waiters) wake(value);
  }

  clear() {
    this.#value = null;
  }

  ready(timeout, failure) {
    if (this.#value) return Promise.resolve(this.#value);
    const { promise, resolve, reject } = Promise.withResolvers();
    const wake = (value) => {
      clearTimeout(timer);
      resolve(value);
    };
    const timer = setTimeout(() => {
      this.#waiters.delete(wake);
      reject(new NotReadyError(failure));
    }, timeout);
    this.#waiters.add(wake);
    return promise;
  }
}
