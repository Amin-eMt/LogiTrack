import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

export type RegistrationType = 'CLIENT' | 'TRANSPORTEUR';

@Component({
  selector: 'app-registration',
  imports: [FormsModule],
  template: `
    <div class="heading"><div><p class="eyebrow">NOUVEAU COMPTE</p>
      <h1>Inscription {{ type() === 'CLIENT' ? 'expéditeur' : 'transporteur' }}</h1></div>
      <button class="quiet" type="button" (click)="cancelled.emit()">Retour</button>
    </div>
    <section class="content-card">
      @if (complete()) {
        <p role="status">Votre compte est créé. Vous pouvez maintenant vous connecter.</p>
        <button (click)="login.emit()">Se connecter</button>
      } @else {
        <form class="stack-form" #form="ngForm" (ngSubmit)="submit()">
          <label>Prénom<input name="prenom" autocomplete="given-name" [(ngModel)]="prenom" required maxlength="100"></label>
          <label>Nom<input name="nom" autocomplete="family-name" [(ngModel)]="nom" required maxlength="100"></label>
          <label>E-mail<input type="email" name="email" autocomplete="email" [(ngModel)]="email" required maxlength="255"></label>
          <label>Mot de passe<input type="password" name="password" autocomplete="new-password"
            [(ngModel)]="password" required minlength="8" maxlength="128"></label>
          <label>Confirmer le mot de passe<input type="password" name="confirmation" autocomplete="new-password"
            [(ngModel)]="confirmation" required></label>
          @if (type() === 'TRANSPORTEUR') {
            <label>Immatriculation du véhicule<input name="plate" [(ngModel)]="plate" required maxlength="20"></label>
            <label>Capacité maximale (kg)<input type="number" name="capacity" [(ngModel)]="capacity"
              required min="1" step="1"></label>
          }
          @if (password && confirmation && password !== confirmation) {
            <p role="alert">Les mots de passe ne correspondent pas.</p>
          }
          @if (error()) { <p role="alert">{{ error() }}</p> }
          <button [disabled]="busy() || form.invalid || password !== confirmation">Créer mon compte</button>
        </form>
      }
    </section>
  `,
})
export class Registration {
  readonly type = input.required<RegistrationType>();
  readonly cancelled = output<void>();
  readonly login = output<void>();
  private readonly http = inject(HttpClient);
  protected readonly busy = signal(false);
  protected readonly complete = signal(false);
  protected readonly error = signal('');
  protected nom = '';
  protected prenom = '';
  protected email = '';
  protected password = '';
  protected confirmation = '';
  protected plate = '';
  protected capacity: number | null = null;
  private generation = 0;

  constructor() {
    effect(() => {
      this.type();
      this.generation++;
      this.nom = this.prenom = this.email = this.password = this.confirmation = this.plate = '';
      this.capacity = null;
      this.complete.set(false);
      this.error.set('');
    });
  }

  protected async submit() {
    if (this.busy() || this.password !== this.confirmation || this.password.length < 8) return;
    if (this.type() === 'TRANSPORTEUR' && (!this.plate.trim() || !this.capacity || !Number.isInteger(this.capacity))) return;
    this.busy.set(true);
    this.error.set('');
    const generation = this.generation;
    try {
      await firstValueFrom(this.http.post(apiBase + '/api/registrations', {
        nom: this.nom.trim(), prenom: this.prenom.trim(), email: this.email.trim(),
        password: this.password, type: this.type(),
        ...(this.type() === 'TRANSPORTEUR' ? { immatriculation: this.plate.trim(), capaciteKg: this.capacity } : {}),
      }));
      if (generation !== this.generation) return;
      this.password = this.confirmation = '';
      this.complete.set(true);
    } catch (error) {
      if (generation !== this.generation) return;
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error.set(status === 409 ? 'Cette adresse ou immatriculation est déjà utilisée.'
        : status === 400 ? 'Vérifiez les informations saisies.'
        : status === 429 ? 'Trop de tentatives. Réessayez dans une minute.'
        : 'Inscription indisponible. Vérifiez la configuration Keycloak ou réessayez plus tard.');
    } finally { this.busy.set(false); }
  }
}
