export class BridgeError extends Error {
  constructor(message, options) {
    super(message, options);
    this.name = new.target.name;
  }
}

export class NotReadyError extends BridgeError {}

export class HttpError extends BridgeError {
  constructor(status, message = `Spotify returned ${status}`) {
    super(message);
    this.status = status;
  }
}

export class SessionExpiredError extends HttpError {
  constructor() {
    super(401, "Session expired, reconnecting");
  }
}

export class RateLimitedError extends HttpError {
  constructor() {
    super(429, "Spotify is rate limiting. Try again in a moment.");
  }
}

const GONE_STATUSES = new Set([404, 410]);

export const isGone = (error) => error instanceof HttpError && GONE_STATUSES.has(error.status);
