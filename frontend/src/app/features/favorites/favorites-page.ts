import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { FavoritesService } from '../../core/favorites.service';
import { errorMessage } from '../../core/error-message';
import { ListingSummary, Page } from '../../core/models';
import { Alert } from '../../shared/alert';
import { ListingCard } from '../../shared/listing-card';
import { Pager } from '../../shared/pager';

@Component({
  selector: 'app-favorites-page',
  imports: [RouterLink, ListingCard, Pager, Alert],
  template: `
    <section class="page">
      <h1>Saved listings</h1>
      <app-alert [message]="error()" />

      @if (loading()) {
        <p class="muted">Loading…</p>
      } @else if (results(); as page) {
        @if (page.items.length === 0) {
          <div class="empty">
            <p>You have not saved anything yet.</p>
            <a routerLink="/">Browse listings</a>
          </div>
        } @else {
          <div class="grid">
            @for (item of page.items; track item.reference) {
              <app-listing-card [listing]="item" />
            }
          </div>
          <app-pager
            [page]="page.page"
            [totalPages]="page.totalPages"
            (pageChange)="goToPage($event)"
          />
        }
      }
    </section>
  `,
  styles: `
    .page { padding: 1.75rem 0 3rem; }
    h1 { margin: 0 0 1.25rem; font-size: 1.35rem; font-weight: 600; }
    .muted { color: var(--muted); }
    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
      gap: 1rem;
    }
    .empty {
      padding: 3rem 1rem; text-align: center;
      border: 1px dashed var(--line); border-radius: 12px;
    }
    .empty p { margin: 0 0 .6rem; }
    .empty a { color: var(--accent-strong); }
  `,
})
export class FavoritesPage {
  private readonly favorites = inject(FavoritesService);

  protected readonly results = signal<Page<ListingSummary> | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.load(0);
  }

  goToPage(page: number): void {
    this.load(page);
  }

  private load(page: number): void {
    this.loading.set(true);
    this.favorites.list(page).subscribe({
      next: (result) => {
        this.results.set(result);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
