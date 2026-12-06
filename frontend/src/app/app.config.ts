import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import { provideRouter, withComponentInputBinding, withViewTransitions } from '@angular/router';
import { routes } from './app.routes';
import { Auth, authInterceptor } from './core/auth';
import { RUNTIME_CONFIG, RuntimeConfig } from './core/runtime-config';
import { onViewTransitionCreated } from './core/view-transitions';

export function createAppConfig(runtimeConfig: RuntimeConfig): ApplicationConfig {
  return {
    providers: [
      provideBrowserGlobalErrorListeners(),
      provideZonelessChangeDetection(),
      { provide: RUNTIME_CONFIG, useValue: runtimeConfig },
      // XHR backend (not withFetch) so the direct-to-S3 upload can report progress.
      provideHttpClient(withInterceptors([authInterceptor])),
      provideAppInitializer(() => inject(Auth).initialize()),
      // Page changes cross-fade and selection indicators slide (motion.scss); no transition on first load.
      provideRouter(
        routes,
        withComponentInputBinding(),
        withViewTransitions({ skipInitialTransition: true, onViewTransitionCreated }),
      ),
    ],
  };
}
