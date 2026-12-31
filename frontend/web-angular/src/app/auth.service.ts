import { computed, inject, Injectable, signal } from '@angular/core';
import { issuer } from './runtime';
import { OAuthService } from 'angular-oauth2-oidc';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  readonly authenticated = signal(false);
  readonly error = signal('');
  readonly actor = computed(() => {
    if (!this.authenticated()) return null;
    const claims = this.oauth.getIdentityClaims() as { sub?: string; preferred_username?: string };
    const payload = this.oauth.getAccessToken().split('.')[1];
    if (!payload || !claims?.sub) return null;
    try {
      const token = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')));
      const roles = token.realm_access?.roles;
      if (token.sub !== claims.sub || !Array.isArray(roles)) return null;
      const normalized = roles.filter((role: unknown): role is string => typeof role === 'string')
        .map((role: string) => role.toLowerCase());
      return {
        id: claims.sub,
        name: claims.preferred_username ?? claims.sub,
        client: normalized.includes('client'),
        carrier: normalized.includes('carrier') || normalized.includes('transporteur'),
        admin: normalized.includes('admin') || normalized.includes('administrateur'),
      };
    } catch {
      return null;
    }
  });

  async initialize(): Promise<void> {
    this.oauth.configure({
      issuer,
      clientId: 'logitrack-web',
      responseType: 'code',
      redirectUri: `${window.location.origin}/auth/callback`,
      postLogoutRedirectUri: `${window.location.origin}/`,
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
      this.error.set('Impossible de joindre Keycloak ou de terminer la connexion.');
    }
  }

  async login(): Promise<void> {
    if (!this.oauth.loginUrl) {
      await this.initialize();
      if (!this.oauth.loginUrl) return;
    }
    this.oauth.initCodeFlow(undefined, { ui_locales: 'fr' });
  }

  async register(): Promise<void> {
    if (!this.oauth.loginUrl) {
      await this.initialize();
      if (!this.oauth.loginUrl) return;
    }
    this.oauth.initCodeFlow(undefined, { prompt: 'create', ui_locales: 'fr' });
  }

  logout(): void {
    this.oauth.logOut();
  }

  accessToken(): string {
    return this.oauth.hasValidAccessToken() ? this.oauth.getAccessToken() : '';
  }
}
