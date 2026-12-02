import { Routes } from '@angular/router';

export const routes: Routes = [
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
    path: 'imports',
    title: 'Imports · HIT Telemetry',
    loadComponent: () => import('./imports/import-page').then((m) => m.ImportPage),
  },
  { path: '**', redirectTo: 'progress' },
];
