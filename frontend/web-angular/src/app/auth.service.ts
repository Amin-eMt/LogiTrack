import { inject, Injectable, signal } from '@angular/core';
import { OAuthService } from 'angular-oauth2-oidc';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  readonly authenticated = signal(false);
  readonly error = signal('');

  async initialize(): Promise<void> {
    this.oauth.configure({
      issuer: 'http://localhost:8180/realms/logitrack',
      clientId: 'logitrack-web',
      responseType: 'code',
      redirectUri: 'http://localhost:4200/auth/callback',
      postLogoutRedirectUri: 'http://localhost:4200/',
      scope: 'openid profile email',
      requireHttps: false, // Local development only.
      showDebugInformation: false,
    });
    this.oauth.events.subscribe(() => this.authenticated.set(this.oauth.hasValidAccessToken()));
    try {
      await this.oauth.loadDiscoveryDocumentAndTryLogin();
      this.authenticated.set(this.oauth.hasValidAccessToken());
      if (window.location.pathname === '/auth/callback') {
        window.history.replaceState({}, document.title, '/');
      }
    } catch {
      this.error.set('Mode aperçu : Keycloak est indisponible. Les fonctions privées nécessitent une connexion.');
    }
  }

  login(): void {
    this.oauth.initCodeFlow();
  }

  logout(): void {
    this.oauth.logOut();
  }
}
