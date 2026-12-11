import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';

import { CategoriesService } from '../../core/categories.service';
import { ListingsService } from '../../core/listings.service';
import { errorMessage } from '../../core/error-message';
import {
  CONDITION_LABELS,
  Category,
  GOVERNORATES,
  ItemCondition,
  ListingSort,
  ListingSummary,
  Page,
  SORT_LABELS,
  SearchCriteria,
  governorateLabel,
} from '../../core/models';
import { Alert } from '../../shared/alert';
import { ListingCard } from '../../shared/listing-card';
import { Pager } from '../../shared/pager';

@Component({
  selector: 'app-search-page',
  imports: [FormsModule, ListingCard, Pager, Alert],
  templateUrl: './search-page.html',
  styleUrl: './search-page.css',
})
export class SearchPage {
  private readonly listings = inject(ListingsService);
  private readonly categoriesService = inject(CategoriesService);

  protected readonly categories = toSignal(this.categoriesService.tree(), {
    initialValue: [] as Category[],
  });

  protected readonly results = signal<Page<ListingSummary> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly governorates = GOVERNORATES;
  protected readonly conditionLabels = CONDITION_LABELS;
  protected readonly sortLabels = SORT_LABELS;
  protected readonly governorateLabel = governorateLabel;

  protected readonly conditions = Object.keys(CONDITION_LABELS) as ItemCondition[];
  protected readonly sorts = Object.keys(SORT_LABELS) as ListingSort[];

  // The live filter state. Bound with ngModel: a search form is exactly the case template-driven
  // forms handle well, and every field is optional so there is nothing to validate.
  protected keyword = '';
  protected category = '';
  protected governorate = '';
  protected condition = '';
  protected minPrice: number | null = null;
  protected maxPrice: number | null = null;
  protected negotiableOnly = false;
  protected sort: ListingSort = 'NEWEST';

  private page = 0;

  constructor() {
    this.runSearch();
  }

  applyFilters(): void {
    this.page = 0;
    this.runSearch();
  }

  clearFilters(): void {
    this.keyword = '';
    this.category = '';
    this.governorate = '';
    this.condition = '';
    this.minPrice = null;
    this.maxPrice = null;
    this.negotiableOnly = false;
    this.sort = 'NEWEST';
    this.applyFilters();
  }

  goToPage(page: number): void {
    this.page = page;
    this.runSearch();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  openCategory(slug: string): void {
    this.category = slug;
    this.applyFilters();
  }

  private runSearch(): void {
    this.loading.set(true);
    this.error.set(null);

    // Relevance only means something with a keyword; without one the API falls back to newest,
    // so the control is kept honest here rather than sending a sort the server will ignore.
    const sort: ListingSort =
      this.sort === 'RELEVANCE' && !this.keyword.trim() ? 'NEWEST' : this.sort;

    const criteria: SearchCriteria = {
      q: this.keyword.trim() || undefined,
      category: this.category || undefined,
      governorate: this.governorate || undefined,
      condition: (this.condition as ItemCondition) || undefined,
      minPrice: this.minPrice ?? undefined,
      maxPrice: this.maxPrice ?? undefined,
      negotiableOnly: this.negotiableOnly || undefined,
      sort,
      page: this.page,
      size: 24,
    };

    this.listings.search(criteria).subscribe({
      next: (page) => {
        this.results.set(page);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(errorMessage(err));
        this.results.set(null);
        this.loading.set(false);
      },
    });
  }
}
