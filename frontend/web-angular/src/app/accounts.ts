import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

interface User { id: string; keycloakSub: string; email: string; nom?: string; prenom?: string; role: string }
interface Carrier { id: string; utilisateurId: string; nomEntreprise: string }

@Component({
  selector: 'app-accounts',
  imports: [FormsModule],
  template: `
    <div class="heading"><div><p class="eyebrow">ADMINISTRATION</p><h1>Profils utilisateurs</h1></div>
      <button class="quiet" [disabled]="busy()" (click)="refresh()">Actualiser</button></div>
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (notice()) { <p role="status">{{ notice() }}</p> }
    <div class="two-columns">
      <section class="content-card">
        <h2>Profils enregistrés</h2>
        @for (user of users(); track user.id) {
          <article class="resource"><strong>{{ user.prenom }} {{ user.nom }}</strong>
            <p>{{ user.email }} <span class="badge">{{ user.role }}</span></p>
            <small>Profil {{ user.id }}</small></article>
        } @empty { <p class="muted">Aucun profil affiché.</p> }
      </section>
      <section class="content-card">
        <h2>Créer un profil</h2>
        <form class="stack-form" #profileForm="ngForm" (ngSubmit)="createUser()">
          <label>Identifiant Keycloak (sub)<input name="sub" [(ngModel)]="sub" required maxlength="255"></label>
          <label>E-mail<input type="email" name="email" [(ngModel)]="email" required></label>
          <label>Nom<input name="nom" [(ngModel)]="nom" maxlength="100"></label>
          <label>Prénom<input name="prenom" [(ngModel)]="prenom" maxlength="100"></label>
          <label>Rôle<select name="role" [(ngModel)]="role">
            <option value="CLIENT">Expéditeur</option><option value="TRANSPORTEUR">Transporteur</option>
            <option value="ADMINISTRATEUR">Administrateur</option>
          </select></label>
          <button [disabled]="busy() || profileForm.invalid">Créer le profil</button>
        </form>
      </section>
    </div>
    <section class="content-card">
      <h2>Enregistrer un transporteur</h2>
      <form class="stack-form" #carrierForm="ngForm" (ngSubmit)="createCarrier()">
        <label>Profil transporteur<select name="carrierUser" [(ngModel)]="carrierUser" required>
          <option value="">Choisir un profil</option>
          @for (user of carrierUsers(); track user.id) {
            <option [value]="user.id">{{ user.email }}</option>
          }
        </select></label>
        <label>Nom de l’entreprise<input name="company" [(ngModel)]="company" required maxlength="255"></label>
        <button [disabled]="busy() || carrierForm.invalid">Créer le transporteur</button>
      </form>
    </section>
  `,
})
export class Accounts implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly users = signal<User[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected sub = '';
  protected email = '';
  protected nom = '';
  protected prenom = '';
  protected role = 'CLIENT';
  protected carrierUser = '';
  protected company = '';

  ngOnInit() { void this.refresh(); }

  protected carrierUsers() { return this.users().filter(user => user.role === 'TRANSPORTEUR'); }

  protected refresh() { return this.run(() => this.loadUsers()); }

  private async loadUsers() {
    this.users.set(await firstValueFrom(this.http.get<User[]>(apiBase + '/api/utilisateurs')));
  }

  protected createUser() {
    return this.run(async () => {
      await firstValueFrom(this.http.post(apiBase + '/api/utilisateurs', {
        keycloakSub: this.sub.trim(), email: this.email.trim(), nom: this.nom.trim(),
        prenom: this.prenom.trim(), role: this.role,
      }));
      this.sub = this.email = this.nom = this.prenom = '';
      this.notice.set('Profil créé.');
      await this.loadUsers();
    });
  }

  protected createCarrier() {
    return this.run(async () => {
      await firstValueFrom(this.http.post<Carrier>(apiBase + '/api/transporteurs', {
        utilisateurId: this.carrierUser, nomEntreprise: this.company.trim(),
      }));
      this.carrierUser = this.company = '';
      this.notice.set('Transporteur créé.');
    });
  }

  private async run(action: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    try { await action(); }
    catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error.set(status === 401 ? 'Session expirée. Reconnectez-vous.'
        : status === 403 ? 'Accès administrateur requis.'
        : status === 409 ? 'Ce profil existe déjà.'
        : 'Opération non confirmée. Vérifiez les données avant de réessayer.');
    } finally { this.busy.set(false); }
  }
}
