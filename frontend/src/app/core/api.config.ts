import { InjectionToken } from '@angular/core';

/**
 * The API's base URL, injected rather than imported so a test can supply its own and a
 * deployment can override it without a rebuild of every service.
 */
export const API_BASE_URL = new InjectionToken<string>('API_BASE_URL', {
  providedIn: 'root',
  factory: () => '/api',
});
