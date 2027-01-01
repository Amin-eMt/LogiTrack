import { ApplicationConfig, importProvidersFrom, inject, provideAppInitializer } from '@angular/core';
import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { OAuthModule } from 'angular-oauth2-oidc';
import { AuthService } from './auth.service';
import { apiBase } from './runtime';

export const appConfig: ApplicationConfig = {
  providers: [
    provideHttpClient(withInterceptorsFromDi()),
    importProvidersFrom(OAuthModule.forRoot({
      resourceServer: {
        allowedUrls: ['/api/shipments', '/api/chauffeurs', '/api/vehicules', '/api/utilisateurs', '/api/transporteurs', '/api/admin/carrier-registrations', '/api/tracking', '/api/notifications', '/auth/check']
          .map(path => apiBase + path),
        sendAccessToken: true,
      },
    })),
    provideAppInitializer(() => inject(AuthService).initialize()),
  ],
};
