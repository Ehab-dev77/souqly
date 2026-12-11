import { Component, input } from '@angular/core';

@Component({
  selector: 'app-alert',
  template: `
    @if (message()) {
      <p class="alert" [class.success]="kind() === 'success'" role="status">{{ message() }}</p>
    }
  `,
  styles: `
    .alert {
      margin: 0 0 1rem; padding: .7rem .9rem; border-radius: 8px;
      border: 1px solid #f0b4b4; background: #fdf1f1; color: #8c2b2b;
      font-size: .9rem;
    }
    .alert.success {
      border-color: #aedcb8; background: #f1faf3; color: #246b37;
    }
  `,
})
export class Alert {
  readonly message = input<string | null>(null);
  readonly kind = input<'error' | 'success'>('error');
}
