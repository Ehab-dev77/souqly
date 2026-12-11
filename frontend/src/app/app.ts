import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="topbar">
      <div class="inner">
        <a routerLink="/" class="brand">souqly</a>

        <nav>
          @if (auth.isSignedIn()) {
            <a routerLink="/favorites" routerLinkActive="active">Saved</a>
            <a routerLink="/my-listings" routerLinkActive="active">My listings</a>
            <a routerLink="/post" class="cta">Post a listing</a>
            <button type="button" class="link" (click)="signOut()">
              Sign out ({{ auth.displayName() }})
            </button>
          } @else {
            <a routerLink="/sign-in" routerLinkActive="active">Sign in</a>
            <a routerLink="/post" class="cta">Post a listing</a>
          }
        </nav>
      </div>
    </header>

    <div class="container">
      <router-outlet />
    </div>

    <footer>
      <p>Souqly — a portfolio project. Listings and sellers are not real.</p>
    </footer>
  `,
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  signOut(): void {
    this.auth.signOut();
    this.router.navigate(['/']);
  }
}
