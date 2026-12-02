import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'imports' },
  {
    path: 'imports',
    title: 'Imports · HIT Telemetry',
    loadComponent: () => import('./imports/import-page').then((m) => m.ImportPage),
  },
  { path: '**', redirectTo: 'imports' },
];
