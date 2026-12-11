import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { ListingsService } from '../../core/listings.service';
import { errorMessage } from '../../core/error-message';
import { ListingSummary, Page } from '../../core/models';
import { Alert } from '../../shared/alert';
import { Pager } from '../../shared/pager';

@Component({
  selector: 'app-my-listings-page',
  imports: [RouterLink, CurrencyPipe, Pager, Alert],
  template: `
    <section class="page">
      <header>
        <h1>My listings</h1>
        <a routerLink="/post" class="primary">Post a listing</a>
      </header>

      <app-alert [message]="error()" />

      @if (loading()) {
        <p class="muted">Loading…</p>
      } @else if (results(); as page) {
        @if (page.items.length === 0) {
          <div class="empty">
            <p>You have not posted anything yet.</p>
            <a routerLink="/post">Post your first listing</a>
          </div>
        } @else {
          <ul class="rows">
            @for (item of page.items; track item.reference) {
              <li>
                <a [routerLink]="['/listings', item.reference]" class="row">
                  <div class="thumb">
                    @if (item.thumbnailUrl) {
                      <img [src]="item.thumbnailUrl" [alt]="''" />
                    } @else {
                      <span>No photo</span>
                    }
                  </div>
                  <div class="body">
                    <h2>{{ item.title }}</h2>
                    <p class="price">
                      {{ item.price | currency: item.currency : 'symbol-narrow' : '1.0-0' }}
                    </p>
                    <p class="stats">
                      {{ item.viewCount }} views · {{ item.favoriteCount }} saves
                    </p>
                  </div>
                  <span class="ref">{{ item.reference }}</span>
                </a>
              </li>
            }
          </ul>

          <app-pager
            [page]="page.page"
            [totalPages]="page.totalPages"
            (pageChange)="goToPage($event)"
          />
        }
      }
    </section>
  `,
  styleUrl: './my-listings-page.css',
})
export class MyListingsPage {
  private readonly listings = inject(ListingsService);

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
    this.listings.mine(page).subscribe({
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
