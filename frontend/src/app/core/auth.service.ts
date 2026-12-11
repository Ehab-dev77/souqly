import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { API_BASE_URL } from './api.config';
import { Account, AuthResponse } from './models';

const TOKEN_KEY = 'souqly.token';
const ACCOUNT_KEY = 'souqly.account';

/**
 * Holds the session.
 *
 * <p>The token lives in localStorage so a refresh does not sign the user out. That is a real
 * trade-off: localStorage is readable by any script on the page, so an XSS bug becomes a stolen
 * session. The alternative — an HttpOnly cookie — needs the API and the app on one origin and
 * brings CSRF back. For this project the simpler option is taken knowingly, and it is written
 * down in the README rather than left as an accident.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  private readonly tokenSignal = signal<string | null>(this.readToken());
  private readonly accountSignal = signal<Account | null>(this.readAccount());

  readonly account = this.accountSignal.asReadonly();
  readonly isSignedIn = computed(() => this.tokenSignal() !== null);
  readonly displayName = computed(() => this.accountSignal()?.displayName ?? '');

  token(): string | null {
    return this.tokenSignal();
  }

  register(body: {
    email: string;
    password: string;
    displayName: string;
    phone?: string;
  }): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.baseUrl}/auth/register`, body)
      .pipe(tap((response) => this.store(response)));
  }

  login(body: { email: string; password: string }): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${this.baseUrl}/auth/login`, body)
      .pipe(tap((response) => this.store(response)));
  }

  updateProfile(body: { displayName: string; phone?: string }): Observable<Account> {
    return this.http
      .put<Account>(`${this.baseUrl}/auth/me`, body)
      .pipe(tap((account) => this.setAccount(account)));
  }

  signOut(): void {
    this.tokenSignal.set(null);
    this.accountSignal.set(null);
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(ACCOUNT_KEY);
  }

  private store(response: AuthResponse): void {
    this.tokenSignal.set(response.accessToken);
    localStorage.setItem(TOKEN_KEY, response.accessToken);
    this.setAccount(response.account);
  }

  private setAccount(account: Account): void {
    this.accountSignal.set(account);
    localStorage.setItem(ACCOUNT_KEY, JSON.stringify(account));
  }

  private readToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  private readAccount(): Account | null {
    const raw = localStorage.getItem(ACCOUNT_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as Account;
    } catch {
      // A corrupted entry must not break start-up; treat it as signed out.
      localStorage.removeItem(ACCOUNT_KEY);
      return null;
    }
  }
}
