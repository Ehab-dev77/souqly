import { HttpErrorResponse } from '@angular/common/http';

import { ApiError } from './models';

/**
 * Turns any failure into one sentence worth showing a person.
 *
 * <p>The API already returns a readable message for every error it raises, so that is preferred;
 * what this adds is a sane answer for the cases the API never sees — the server being down, or
 * the browser being offline.
 */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Could not reach the server. Check your connection and try again.';
    }
    const body = error.error as ApiError | null;
    if (body?.fieldErrors && Object.keys(body.fieldErrors).length > 0) {
      return Object.entries(body.fieldErrors)
        .map(([field, message]) => `${field}: ${message}`)
        .join('. ');
    }
    if (body?.message) {
      return body.message;
    }
    if (error.status >= 500) {
      return 'Something went wrong on our side. Please try again.';
    }
  }
  return 'Something went wrong. Please try again.';
}
