import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { FavoritesService } from '../../core/favorites.service';
import { ListingsService } from '../../core/listings.service';
import { errorMessage } from '../../core/error-message';
import { CONDITION_LABELS, ListingDetail, governorateLabel } from '../../core/models';
import { Alert } from '../../shared/alert';

@Component({
  selector: 'app-listing-detail-page',
  imports: [RouterLink, CurrencyPipe, DatePipe, Alert],
  templateUrl: './listing-detail-page.html',
  styleUrl: './listing-detail-page.css',
})
export class ListingDetailPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly listings = inject(ListingsService);
  private readonly favorites = inject(FavoritesService);
  protected readonly auth = inject(AuthService);

  protected readonly listing = signal<ListingDetail | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly activeImage = signal(0);
  protected readonly phoneRevealed = signal(false);

  protected readonly conditionLabels = CONDITION_LABELS;
  protected readonly governorateLabel = governorateLabel;

  private reference = '';

  constructor() {
    this.reference = this.route.snapshot.paramMap.get('reference') ?? '';
    this.load();
  }

  selectImage(index: number): void {
    this.activeImage.set(index);
  }

  revealPhone(): void {
    this.phoneRevealed.set(true);
  }

  toggleFavorite(): void {
    const current = this.listing();
    if (!current) {
      return;
    }
    if (!this.auth.isSignedIn()) {
      this.router.navigate(['/sign-in'], {
        queryParams: { returnTo: `/listings/${this.reference}` },
      });
      return;
    }

    const wasFavorited = current.favoritedByMe;
    // Flipped straight away so the heart responds to the tap; reverted if the call fails.
    this.listing.set({
      ...current,
      favoritedByMe: !wasFavorited,
      favoriteCount: current.favoriteCount + (wasFavorited ? -1 : 1),
    });

    const request = wasFavorited
      ? this.favorites.remove(this.reference)
      : this.favorites.add(this.reference);

    request.subscribe({
      error: (err) => {
        this.listing.set(current);
        this.error.set(errorMessage(err));
      },
    });
  }

  markSold(): void {
    this.listings.markSold(this.reference).subscribe({
      next: (updated) => {
        this.listing.set(updated);
        this.notice.set('Marked as sold.');
      },
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  publish(): void {
    this.listings.publish(this.reference).subscribe({
      next: (updated) => {
        this.listing.set(updated);
        this.notice.set('Your listing is live for the next 30 days.');
      },
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  remove(): void {
    this.listings.remove(this.reference).subscribe({
      next: () => this.router.navigate(['/my-listings']),
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  private load(): void {
    this.loading.set(true);
    this.listings.get(this.reference).subscribe({
      next: (detail) => {
        this.listing.set(detail);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.loading.set(false);
      },
    });
  }
}
