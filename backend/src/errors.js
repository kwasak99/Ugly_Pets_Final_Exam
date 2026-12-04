'use strict';

// An error whose message is safe to show to the user (B7).
class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

// Outermost middleware: every failure leaves the server as { "error": "..." }.
function errorHandler() {
  return async (ctx, next) => {
    try {
      await next();
    } catch (err) {
      let status = 500;
      let message = 'Something went wrong on the server.';

      if (err instanceof HttpError) {
        status = err.status;
        message = err.message;
      } else if (err && err.code === 'LIMIT_FILE_SIZE') {
        status = 400;
        message = 'Photo must be 5 MB or smaller.';
      } else if (err && typeof err.code === 'string' && err.code.startsWith('LIMIT_')) {
        status = 400;
        message = 'Invalid upload. Send one photo in the "photo" field and a "name".';
      } else if (err && err.status >= 400 && err.status < 500) {
        status = 400; // e.g. malformed JSON from the body parser
        message = 'Invalid request body.';
      } else {
        console.error(err);
      }

      ctx.status = status;
      ctx.body = { error: message };
    }
  };
}

module.exports = { HttpError, errorHandler };
