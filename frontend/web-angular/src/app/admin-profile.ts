import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

interface MyProfile {
  email: string;
  prenom: string;
  nom: string;
  role: string;
}

@Component({
  selector: 'app-admin-profile',
  imports: [FormsModule],
  template: `
    <section class="profile-page">
      <header class="heading"><div><p class="eyebrow">COMPTE PERSONNEL</p><h1>Mon profil</h1><p>Consultez et modifiez vos coordonnées administrateur.</p></div></header>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (notice()) { <p class="notice" role="status">{{ notice() }}</p> }
      <article class="profile-card">
        @if (loading()) { <p>Chargement du profil…</p> } @else {
          <form class="profile-form" #form="ngForm" (ngSubmit)="save()">
            <label>Prénom<input name="prenom" [(ngModel)]="prenom" required maxlength="100"></label>
            <label>Nom<input name="nom" [(ngModel)]="nom" required maxlength="100"></label>
            <label>E-mail Keycloak<input name="email" [value]="email()" readonly><small>Modifiez l’adresse depuis la gestion du compte Keycloak.</small></label>
            <button [disabled]="busy() || form.invalid">{{ busy() ? 'Enregistrement…' : 'Enregistrer les modifications' }}</button>
          </form>
        }
      </article>
    </section>
  `,
  styles: [`
    :host{display:block;color:#102f42}.profile-page{display:grid;gap:20px}.heading h1{margin:0;font-size:clamp(28px,4vw,40px);letter-spacing:-.04em}.heading p:not(.eyebrow){margin:8px 0 0;color:#627b88}.eyebrow{margin:0 0 7px;color:#087b71;font-size:11px;font-weight:800;letter-spacing:1.3px}.profile-card{max-width:720px;padding:24px;background:#fff;border:1px solid #dce5e9;border-radius:16px;box-shadow:0 8px 24px #17394b08}.profile-form{display:grid;gap:16px}.profile-form label{display:grid;gap:7px;font-weight:700}.profile-form input{min-height:44px;padding:10px 12px;border:1px solid #cddde1;border-radius:9px;font:inherit;color:#102f42}.profile-form input[readonly]{background:#f2f6f7;color:#617885}.profile-form small{color:#718894;font-weight:400}.profile-form button{justify-self:start;padding:12px 16px;border:0;border-radius:9px;background:#087b71;color:#fff;font:inherit;font-weight:750;cursor:pointer}.profile-form button:disabled{opacity:.55}.error,.notice{max-width:720px;padding:12px 14px;border-radius:10px}.error{background:#fff1ef;color:#9b3f34}.notice{background:#e9f7ef;color:#16683b}
  `],
})
export class AdminProfile implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly email = signal('');
  protected prenom = '';
  protected nom = '';
  private readonly endpoint = apiBase + '/api/utilisateurs/me';

  ngOnInit(): void { void this.load(); }

  private async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try {
      const profile = await firstValueFrom(this.http.get<MyProfile>(this.endpoint));
      this.prenom = profile.prenom ?? ''; this.nom = profile.nom ?? ''; this.email.set(profile.email ?? '');
    } catch (error) { this.showError(error); }
    finally { this.loading.set(false); }
  }

  protected async save(): Promise<void> {
    this.busy.set(true); this.error.set(''); this.notice.set('');
    try {
      await firstValueFrom(this.http.put<MyProfile>(this.endpoint, { prenom: this.prenom.trim(), nom: this.nom.trim() }));
      this.notice.set('Votre profil a été mis à jour.');
    } catch (error) { this.showError(error); }
    finally { this.busy.set(false); }
  }

  private showError(error: unknown): void {
    const status = error instanceof HttpErrorResponse ? error.status : 0;
    this.error.set(status === 401 ? 'Session expirée. Reconnectez-vous.' : status === 403 ? 'Votre compte ne peut pas modifier ce profil.' : status === 0 ? 'Service de profil inaccessible.' : `Mise à jour impossible (HTTP ${status}).`);
  }
}
