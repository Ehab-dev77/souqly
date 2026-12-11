import { CurrencyPipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { CONDITION_LABELS, ListingSummary, governorateLabel } from '../core/models';

@Component({
  selector: 'app-listing-card',
  imports: [RouterLink, CurrencyPipe],
  template: `
    <a class="card" [routerLink]="['/listings', listing().reference]">
      <div class="thumb">
        @if (listing().thumbnailUrl) {
          <img [src]="listing().thumbnailUrl" [alt]="listing().title" loading="lazy" />
        } @else {
          <span class="no-photo">No photo</span>
        }
        @if (listing().imageCount > 1) {
          <span class="count">{{ listing().imageCount }} photos</span>
        }
      </div>

      <div class="body">
        <p class="price">
          {{ listing().price | currency: listing().currency : 'symbol-narrow' : '1.0-0' }}
          @if (listing().negotiable) {
            <span class="negotiable">negotiable</span>
          }
        </p>
        <h3 class="title">{{ listing().title }}</h3>
        <p class="meta">
          {{ conditionLabel }} · {{ location }}
        </p>
      </div>
    </a>
  `,
  styles: `
    .card {
      display: flex;
      flex-direction: column;
      border: 1px solid var(--line);
      border-radius: 10px;
      overflow: hidden;
      background: var(--surface);
      text-decoration: none;
      color: inherit;
      transition: border-color .15s, transform .15s;
    }
    .card:hover { border-color: var(--accent); transform: translateY(-2px); }
    .thumb {
      position: relative;
      aspect-ratio: 4 / 3;
      background: var(--surface-alt);
      display: grid;
      place-items: center;
    }
    .thumb img { width: 100%; height: 100%; object-fit: cover; }
    .no-photo { color: var(--muted); font-size: .85rem; }
    .count {
      position: absolute; bottom: .4rem; right: .4rem;
      background: rgba(0,0,0,.65); color: #fff;
      font-size: .7rem; padding: .15rem .4rem; border-radius: 4px;
    }
    .body { padding: .7rem .8rem .9rem; display: grid; gap: .3rem; }
    .price { margin: 0; font-weight: 600; font-size: 1.05rem; color: var(--accent-strong); }
    .negotiable {
      font-weight: 400; font-size: .7rem; color: var(--muted);
      border: 1px solid var(--line); border-radius: 999px; padding: .05rem .4rem;
      margin-inline-start: .35rem;
    }
    .title {
      margin: 0; font-size: .95rem; font-weight: 500; line-height: 1.35;
      display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical;
      overflow: hidden;
    }
    .meta { margin: 0; font-size: .8rem; color: var(--muted); }
  `,
})
export class ListingCard {
  readonly listing = input.required<ListingSummary>();

  get conditionLabel(): string {
    return CONDITION_LABELS[this.listing().condition];
  }

  get location(): string {
    const governorate = governorateLabel(this.listing().governorate);
    const area = this.listing().area;
    return area ? `${area}, ${governorate}` : governorate;
  }
}
