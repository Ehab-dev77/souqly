import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { errorMessage } from '../../core/error-message';
import { Alert } from '../../shared/alert';

@Component({
  selector: 'app-register-page',
  imports: [ReactiveFormsModule, RouterLink, Alert],
  template: `
    <section class="auth">
      <h1>Create an account</h1>
      <app-alert [message]="error()" />

      <form [formGroup]="form" (ngSubmit)="submit()">
        <label>
          Name
          <input type="text" formControlName="displayName" autocomplete="name" />
          @if (touchedInvalid('displayName')) {
            <small class="err">Tell buyers what to call you.</small>
          }
        </label>
        <label>
          Email
          <input type="email" formControlName="email" autocomplete="email" />
          @if (touchedInvalid('email')) {
            <small class="err">Enter a valid email address.</small>
          }
        </label>
        <label>
          Password
          <input type="password" formControlName="password" autocomplete="new-password" />
          @if (touchedInvalid('password')) {
            <small class="err">At least 8 characters.</small>
          }
        </label>
        <label>
          Mobile <span class="optional">(optional, shown on your listings)</span>
          <input type="tel" formControlName="phone" placeholder="01012345678" />
          @if (touchedInvalid('phone')) {
            <small class="err">An 11-digit number starting 01, or leave it empty.</small>
          }
        </label>
        <button type="submit" [disabled]="busy()">
          {{ busy() ? 'Creating…' : 'Create account' }}
        </button>
      </form>

      <p class="alt">
        Already have an account? <a routerLink="/sign-in">Sign in</a>
      </p>
    </section>
  `,
  styleUrl: './auth.css',
})
export class RegisterPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly formBuilder = inject(FormBuilder);

  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  private readonly returnTo = this.route.snapshot.queryParamMap.get('returnTo') ?? '/';

  protected readonly form = this.formBuilder.nonNullable.group({
    displayName: ['', [Validators.required, Validators.minLength(2)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    // Mirrors the API's rule so a typo is caught here rather than after a round trip.
    phone: ['', Validators.pattern(/^(01\d{9})?$/)],
  });

  touchedInvalid(field: string): boolean {
    const control = this.form.get(field);
    return !!control && control.touched && control.invalid;
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set(null);

    const { displayName, email, password, phone } = this.form.getRawValue();

    this.auth
      .register({ displayName, email, password, phone: phone || undefined })
      .subscribe({
        next: () => this.router.navigateByUrl(this.returnTo),
        error: (err) => {
          this.busy.set(false);
          this.error.set(errorMessage(err));
        },
      });
  }
}
