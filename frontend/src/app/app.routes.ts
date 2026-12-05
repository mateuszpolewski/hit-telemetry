import { Routes } from '@angular/router';
import { authGuard } from './core/auth';

export const routes: Routes = [
  {
    path: '',
    canActivateChild: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'progress' },
      {
        path: 'progress',
        title: 'Progress · HIT Telemetry',
        loadComponent: () => import('./progress/progress-page').then((m) => m.ProgressPage),
      },
      {
        path: 'progress/:exerciseId',
        title: 'Progress · HIT Telemetry',
        loadComponent: () => import('./progress/progress-page').then((m) => m.ProgressPage),
      },
      {
        path: 'review',
        title: 'Year in review · HIT Telemetry',
        loadComponent: () => import('./review/review-page').then((m) => m.ReviewPage),
      },
      {
        path: 'review/:year',
        title: 'Year in review · HIT Telemetry',
        loadComponent: () => import('./review/review-page').then((m) => m.ReviewPage),
      },
      {
        path: 'imports',
        title: 'Imports · HIT Telemetry',
        loadComponent: () => import('./imports/import-page').then((m) => m.ImportPage),
      },
      { path: '**', redirectTo: 'progress' },
    ],
  },
];
