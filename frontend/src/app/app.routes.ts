import { Routes } from '@angular/router';

import { authGuard } from './core/auth.guard';

/**
 * Every page but the search and the detail view is lazily loaded, so a first-time visitor who
 * only browses never downloads the posting form or the account screens.
 */
export const routes: Routes = [
  {
    path: '',
    title: 'Souqly — buy and sell in Egypt',
    loadComponent: () =>
      import('./features/search/search-page').then((m) => m.SearchPage),
  },
  {
    path: 'sign-in',
    title: 'Sign in — Souqly',
    loadComponent: () =>
      import('./features/auth/sign-in-page').then((m) => m.SignInPage),
  },
  {
    path: 'register',
    title: 'Create an account — Souqly',
    loadComponent: () =>
      import('./features/auth/register-page').then((m) => m.RegisterPage),
  },
  {
    path: 'post',
    title: 'Post a listing — Souqly',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/listing-form/listing-form-page').then((m) => m.ListingFormPage),
  },
  {
    path: 'my-listings',
    title: 'My listings — Souqly',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/my-listings/my-listings-page').then((m) => m.MyListingsPage),
  },
  {
    path: 'favorites',
    title: 'Saved listings — Souqly',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/favorites/favorites-page').then((m) => m.FavoritesPage),
  },
  {
    path: 'listings/:reference/edit',
    title: 'Edit listing — Souqly',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/listing-form/listing-form-page').then((m) => m.ListingFormPage),
  },
  {
    path: 'listings/:reference',
    loadComponent: () =>
      import('./features/listing-detail/listing-detail-page').then(
        (m) => m.ListingDetailPage,
      ),
  },
  { path: '**', redirectTo: '' },
];
