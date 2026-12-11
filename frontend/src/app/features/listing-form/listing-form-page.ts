import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';

import { CategoriesService } from '../../core/categories.service';
import { ListingsService } from '../../core/listings.service';
import { errorMessage } from '../../core/error-message';
import {
  CONDITION_LABELS,
  Category,
  GOVERNORATES,
  ItemCondition,
  ListingDetail,
  governorateLabel,
} from '../../core/models';
import { Alert } from '../../shared/alert';

@Component({
  selector: 'app-listing-form-page',
  imports: [ReactiveFormsModule, RouterLink, Alert],
  templateUrl: './listing-form-page.html',
  styleUrl: './listing-form-page.css',
})
export class ListingFormPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly listings = inject(ListingsService);
  private readonly categoriesService = inject(CategoriesService);
  private readonly formBuilder = inject(FormBuilder);

  protected readonly categories = toSignal(this.categoriesService.tree(), {
    initialValue: [] as Category[],
  });

  protected readonly saving = signal(false);
  protected readonly uploading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly listing = signal<ListingDetail | null>(null);

  protected readonly governorates = GOVERNORATES;
  protected readonly governorateLabel = governorateLabel;
  protected readonly conditionLabels = CONDITION_LABELS;
  protected readonly conditions = Object.keys(CONDITION_LABELS) as ItemCondition[];

  /**
   * Reactive rather than template-driven: this form has real rules, and the limits mirror the
   * ones the API enforces so a mistake is caught before a round trip rather than after it.
   */
  protected readonly form = this.formBuilder.nonNullable.group({
    categorySlug: ['', Validators.required],
    title: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(140)]],
    description: [
      '',
      [Validators.required, Validators.minLength(20), Validators.maxLength(4000)],
    ],
    price: [0, [Validators.required, Validators.min(0)]],
    negotiable: [false],
    condition: ['USED_GOOD' as ItemCondition, Validators.required],
    governorate: ['CAIRO', Validators.required],
    area: [''],
  });

  protected readonly reference = signal<string | null>(null);

  constructor() {
    const reference = this.route.snapshot.paramMap.get('reference');
    if (reference) {
      this.reference.set(reference);
      this.loadForEdit(reference);
    }
  }

  get isEdit(): boolean {
    return this.reference() !== null;
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.error.set(null);

    const value = {
      ...this.form.getRawValue(),
      area: this.form.getRawValue().area.trim() || null,
    };

    const request = this.isEdit
      ? this.listings.update(this.reference()!, value)
      : this.listings.create(value);

    request.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.listing.set(saved);
        this.reference.set(saved.reference);
        this.notice.set(
          this.isEdit
            ? 'Changes saved.'
            : 'Saved as a draft. Add at least one photo, then publish.',
        );
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(errorMessage(err));
      },
    });
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    const reference = this.reference();

    if (!file || !reference) {
      return;
    }

    this.uploading.set(true);
    this.error.set(null);

    this.listings.uploadImage(reference, file).subscribe({
      next: (updated) => {
        this.listing.set(updated);
        this.uploading.set(false);
        // Cleared so selecting the same file again still fires a change event.
        input.value = '';
      },
      error: (err) => {
        this.uploading.set(false);
        input.value = '';
        this.error.set(errorMessage(err));
      },
    });
  }

  deleteImage(imageId: number): void {
    const reference = this.reference();
    if (!reference) {
      return;
    }
    this.listings.deleteImage(reference, imageId).subscribe({
      next: (updated) => this.listing.set(updated),
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  publish(): void {
    const reference = this.reference();
    if (!reference) {
      return;
    }
    this.listings.publish(reference).subscribe({
      next: () => this.router.navigate(['/listings', reference]),
      error: (err) => this.error.set(errorMessage(err)),
    });
  }

  hasError(field: string, rule: string): boolean {
    const control = this.form.get(field);
    return !!control && control.touched && control.hasError(rule);
  }

  private loadForEdit(reference: string): void {
    this.listings.get(reference).subscribe({
      next: (detail) => {
        this.listing.set(detail);
        this.form.patchValue({
          categorySlug: detail.categorySlug,
          title: detail.title,
          description: detail.description,
          price: detail.price,
          negotiable: detail.negotiable,
          condition: detail.condition,
          governorate: detail.governorate,
          area: detail.area ?? '',
        });
      },
      error: (err) => this.error.set(errorMessage(err)),
    });
  }
}
