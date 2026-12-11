import { Component, computed, input, output } from '@angular/core';

@Component({
  selector: 'app-pager',
  template: `
    @if (totalPages() > 1) {
      <nav class="pager" aria-label="Pagination">
        <button type="button" [disabled]="page() === 0" (click)="go(page() - 1)">
          Previous
        </button>
        <span>Page {{ page() + 1 }} of {{ totalPages() }}</span>
        <button type="button" [disabled]="page() + 1 >= totalPages()" (click)="go(page() + 1)">
          Next
        </button>
      </nav>
    }
  `,
  styles: `
    .pager {
      display: flex; align-items: center; justify-content: center;
      gap: 1rem; margin: 2rem 0 1rem; font-size: .9rem; color: var(--muted);
    }
    button {
      border: 1px solid var(--line); background: var(--surface);
      padding: .45rem .9rem; border-radius: 8px; cursor: pointer; font: inherit;
    }
    button:disabled { opacity: .45; cursor: default; }
    button:not(:disabled):hover { border-color: var(--accent); }
  `,
})
export class Pager {
  readonly page = input.required<number>();
  readonly totalPages = input.required<number>();
  readonly pageChange = output<number>();

  protected readonly lastPage = computed(() => this.totalPages() - 1);

  go(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.pageChange.emit(page);
    }
  }
}
