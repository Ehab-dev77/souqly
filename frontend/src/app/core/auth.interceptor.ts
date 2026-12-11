import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { AuthService } from './auth.service';

/**
 * Attaches the bearer token, and signs the user out when the API says the token is no longer
 * good — otherwise the app keeps showing a signed-in header while every request fails.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const token = auth.token();

  const authorized = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(authorized).pipe(
    catchError((error: unknown) => {
      const isExpiredSession =
        error instanceof HttpErrorResponse && error.status === 401 && token !== null;

      if (isExpiredSession) {
        auth.signOut();
        router.navigate(['/sign-in'], {
          queryParams: { reason: 'session-expired' },
        });
      }
      return throwError(() => error);
    }),
  );
};
