import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import { provideRouter } from '@angular/router';

import { routes } from './app.routes';
import { apiKeyInterceptor } from './api-key.interceptor';
import { RuntimeConfig } from './runtime-config';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // The API key comes from /config.json, which the deployment provides, before the first request
    provideAppInitializer(() => inject(RuntimeConfig).load()),
    provideHttpClient(
      withInterceptors([apiKeyInterceptor]),
      // Angular repeats the MFA's CSRF token in the header X-XSRF-TOKEN of every write to a relative URL
      withXsrfConfiguration({ cookieName: '__Host-XSRF-TOKEN' })
    ),
    provideRouter(routes)
  ]
};
