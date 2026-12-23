import { inject, Injectable, signal } from '@angular/core';
import { OAuthService } from 'angular-oauth2-oidc';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  readonly authenticated = signal(false);
  readonly error = signal('');
  readonly subject = signal('');
  readonly username = signal('');
  readonly roles = signal<string[]>([]);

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
    this.oauth.events.subscribe(() => this.refreshIdentity());
    try {
      await this.oauth.loadDiscoveryDocumentAndTryLogin();
      this.refreshIdentity();
      this.error.set('');
      if (window.location.pathname === '/auth/callback') {
        window.history.replaceState({}, document.title, '/');
      }
    } catch {
      this.error.set('Keycloak est indisponible. Démarrez les services locaux pour vous connecter.');
    }
  }

  login(): void {
    this.oauth.initCodeFlow();
  }

  logout(): void {
    this.oauth.logOut();
  }

  hasRole(role: string): boolean {
    return this.roles().includes(role);
  }

  private refreshIdentity(): void {
    const connected = this.oauth.hasValidAccessToken();
    this.authenticated.set(connected);
    if (!connected) {
      this.subject.set('');
      this.username.set('');
      this.roles.set([]);
      return;
    }
    try {
      const payload = this.oauth.getAccessToken().split('.')[1];
      const base64 = payload.replace(/-/g, '+').replace(/_/g, '/');
      const claims = JSON.parse(atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='))) as {
        sub?: string;
        preferred_username?: string;
        realm_access?: { roles?: string[] };
      };
      this.subject.set(claims.sub ?? '');
      this.username.set(claims.preferred_username ?? 'Utilisateur');
      this.roles.set(claims.realm_access?.roles ?? []);
    } catch {
      this.subject.set('');
      this.username.set('Utilisateur');
      this.roles.set([]);
    }
  }
}
