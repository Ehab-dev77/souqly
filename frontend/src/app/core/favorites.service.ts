import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from './api.config';
import { ListingSummary, Page } from './models';

@Injectable({ providedIn: 'root' })
export class FavoritesService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  list(page = 0, size = 20): Observable<Page<ListingSummary>> {
    return this.http.get<Page<ListingSummary>>(`${this.baseUrl}/favorites`, {
      params: new HttpParams().set('page', page).set('size', size),
    });
  }

  add(reference: string): Observable<void> {
    return this.http.put<void>(`${this.baseUrl}/favorites/${reference}`, {});
  }

  remove(reference: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/favorites/${reference}`);
  }
}
