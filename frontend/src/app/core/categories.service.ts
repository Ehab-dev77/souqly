import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';

import { API_BASE_URL } from './api.config';
import { Category } from './models';

@Injectable({ providedIn: 'root' })
export class CategoriesService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  /**
   * The tree never changes while the app is open, so it is fetched once and shared — otherwise
   * every page that shows the category menu would request it again.
   */
  private readonly tree$ = this.http
    .get<Category[]>(`${this.baseUrl}/categories`)
    .pipe(shareReplay({ bufferSize: 1, refCount: false }));

  tree(): Observable<Category[]> {
    return this.tree$;
  }
}
