import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from './api.config';
import {
  ListingDetail,
  ListingFormValue,
  ListingSummary,
  Page,
  SearchCriteria,
} from './models';

@Injectable({ providedIn: 'root' })
export class ListingsService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  search(criteria: SearchCriteria): Observable<Page<ListingSummary>> {
    return this.http.get<Page<ListingSummary>>(`${this.baseUrl}/listings`, {
      params: this.toParams(criteria),
    });
  }

  get(reference: string): Observable<ListingDetail> {
    return this.http.get<ListingDetail>(`${this.baseUrl}/listings/${reference}`);
  }

  create(value: ListingFormValue): Observable<ListingDetail> {
    return this.http.post<ListingDetail>(`${this.baseUrl}/listings`, value);
  }

  update(reference: string, value: ListingFormValue): Observable<ListingDetail> {
    return this.http.put<ListingDetail>(`${this.baseUrl}/listings/${reference}`, value);
  }

  publish(reference: string): Observable<ListingDetail> {
    return this.http.patch<ListingDetail>(
      `${this.baseUrl}/listings/${reference}/publish`,
      {},
    );
  }

  markSold(reference: string): Observable<ListingDetail> {
    return this.http.patch<ListingDetail>(`${this.baseUrl}/listings/${reference}/sold`, {});
  }

  remove(reference: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/listings/${reference}`);
  }

  mine(page = 0, size = 20): Observable<Page<ListingSummary>> {
    return this.http.get<Page<ListingSummary>>(`${this.baseUrl}/listings/mine`, {
      params: new HttpParams().set('page', page).set('size', size),
    });
  }

  uploadImage(reference: string, file: File): Observable<ListingDetail> {
    const form = new FormData();
    form.append('file', file);
    // No Content-Type header: the browser must set the multipart boundary itself.
    return this.http.post<ListingDetail>(
      `${this.baseUrl}/listings/${reference}/images`,
      form,
    );
  }

  deleteImage(reference: string, imageId: number): Observable<ListingDetail> {
    return this.http.delete<ListingDetail>(
      `${this.baseUrl}/listings/${reference}/images/${imageId}`,
    );
  }

  /** Only the criteria the user actually set are sent, so the URL stays readable. */
  private toParams(criteria: SearchCriteria): HttpParams {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(criteria)) {
      if (value !== undefined && value !== null && value !== '' && value !== false) {
        params = params.set(key, String(value));
      }
    }
    return params;
  }
}
