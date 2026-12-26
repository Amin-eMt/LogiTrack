import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

interface User { id: string; keycloakSub: string; role: string }
interface Carrier { id: string; utilisateurId: string; nomEntreprise: string }
interface Driver { id: string; utilisateurId: string; permis: string; disponible: boolean }
interface Vehicle { id: string; immatriculation: string; capaciteKg: number; disponible: boolean }

@Component({
  selector: 'app-fleet',
  imports: [FormsModule],
  template: `
    <div class="heading">
      <div><p class="eyebrow">RESSOURCES</p><h1>Gestion de flotte</h1></div>
      <button class="quiet" [disabled]="busy()" (click)="initialize()">Actualiser</button>
    </div>
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (notice()) { <p role="status">{{ notice() }}</p> }
    @if (busy()) { <p role="status">Chargement…</p> }
    @if (actor().admin) {
      <section class="content-card">
        <label>Transporteur
          <select [ngModel]="carrierId()" (ngModelChange)="selectCarrier($event)">
            <option value="">Choisir un transporteur</option>
            @for (carrier of carriers(); track carrier.id) {
              <option [value]="carrier.id">{{ carrier.nomEntreprise }}</option>
            }
          </select>
        </label>
      </section>
    }
    @if (carrierId()) {
      <div class="two-columns">
        <section class="content-card">
          <div class="line"><h2>Profils de conduite</h2><span class="badge">{{ drivers().length }}</span></div>
          <p class="muted">Le transporteur conduit lui-même. Son profil de conduite est créé à la première affectation.</p>
          @for (driver of drivers(); track driver.id) {
            <article class="resource">
              <strong>Permis {{ driver.permis || 'non renseigné' }}</strong>
              <small>Profil {{ driver.utilisateurId }}</small>
              <span class="badge">{{ driver.disponible ? 'Disponible' : 'Indisponible' }}</span>
              <button class="quiet" [disabled]="busy()" (click)="toggle('chauffeurs', driver.id, !driver.disponible)">
                {{ driver.disponible ? 'Rendre indisponible' : 'Rendre disponible' }}
              </button>
            </article>
          } @empty { <p class="muted">Aucun chauffeur pour ce transporteur.</p> }
        </section>
        <section class="content-card">
          <div class="line"><h2>Véhicules</h2><span class="badge">{{ vehicles().length }}</span></div>
          @for (vehicle of vehicles(); track vehicle.id) {
            <article class="resource">
              <strong>{{ vehicle.immatriculation }}</strong>
              <small>{{ vehicle.capaciteKg }} kg</small>
              <span class="badge">{{ vehicle.disponible ? 'Disponible' : 'Indisponible' }}</span>
              <button class="quiet" [disabled]="busy()" (click)="toggle('vehicules', vehicle.id, !vehicle.disponible)">
                {{ vehicle.disponible ? 'Rendre indisponible' : 'Rendre disponible' }}
              </button>
            </article>
          } @empty { <p class="muted">Aucun véhicule pour ce transporteur.</p> }
          @if (vehicles().length === 0) {
          <form class="stack-form" #vehicleForm="ngForm" (ngSubmit)="addVehicle()">
            <h3>Ajouter un véhicule</h3>
            <label>Immatriculation<input name="plate" [(ngModel)]="plate" required maxlength="20"></label>
            <label>Capacité (kg)<input type="number" name="capacity" [(ngModel)]="capacity" required min="1" step="1"></label>
            <button [disabled]="busy() || vehicleForm.invalid">Ajouter le véhicule</button>
          </form>
          } @else if (vehicles().length > 1) {
            <p role="alert">Plusieurs véhicules sont enregistrés. Faites vérifier ce profil par l’administrateur.</p>
          }
        </section>
      </div>
    } @else if (!busy() && !actor().admin && !error()) {
      <section class="content-card"><p>Aucun profil transporteur associé à ce compte.</p></section>
    }
  `,
})
export class Fleet implements OnInit {
  readonly actor = input.required<{ id: string; admin: boolean }>();
  private readonly http = inject(HttpClient);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly carriers = signal<Carrier[]>([]);
  protected readonly carrierId = signal('');
  protected readonly drivers = signal<Driver[]>([]);
  protected readonly vehicles = signal<Vehicle[]>([]);
  protected plate = '';
  protected capacity: number | null = null;

  ngOnInit() { void this.initialize(); }

  protected initialize() {
    return this.run(async () => {
      this.carrierId.set('');
      this.drivers.set([]);
      this.vehicles.set([]);
      if (this.actor().admin) {
        this.carriers.set(await firstValueFrom(this.http.get<Carrier[]>(apiBase + '/api/transporteurs')));
      } else {
        const users = await firstValueFrom(this.http.get<User[]>(apiBase + '/api/utilisateurs'));
        const user = users.find(u => u.keycloakSub === this.actor().id);
        if (!user) return;
        const matches = await firstValueFrom(this.http.get<Carrier[]>(apiBase + '/api/transporteurs/utilisateur/' + encodeURIComponent(user.id)));
        const carrier = matches.find(item => item.utilisateurId === user.id);
        if (!carrier) return;
        this.carriers.set([carrier]);
        this.carrierId.set(carrier.id);
        await this.loadResources();
      }
    });
  }

  protected selectCarrier(id: string) {
    if (this.busy()) return;
    this.carrierId.set(id);
    this.drivers.set([]);
    this.vehicles.set([]);
    if (id) void this.run(() => this.loadResources());
  }

  private async loadResources() {
    const id = encodeURIComponent(this.carrierId());
    const [drivers, vehicles] = await Promise.all([
      firstValueFrom(this.http.get<Driver[]>(apiBase + '/api/chauffeurs/transporteur/' + id)),
      firstValueFrom(this.http.get<Vehicle[]>(apiBase + '/api/vehicules/transporteur/' + id)),
    ]);
    this.drivers.set(drivers);
    this.vehicles.set(vehicles);
  }

  protected addVehicle() {
    return this.run(async () => {
      await firstValueFrom(this.http.post(apiBase + '/api/vehicules', {
        transporteurId: this.carrierId(), immatriculation: this.plate.trim(), capaciteKg: this.capacity, disponible: true,
      }));
      this.plate = '';
      this.capacity = null;
      this.notice.set('Véhicule ajouté.');
      await this.loadResources();
    });
  }

  protected toggle(resource: 'chauffeurs' | 'vehicules', id: string, available: boolean) {
    return this.run(async () => {
      await firstValueFrom(this.http.patch(apiBase + '/api/' + resource + '/' + encodeURIComponent(id)
        + '/disponible?disponible=' + available, {}));
      this.notice.set('Disponibilité mise à jour.');
      await this.loadResources();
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
        : status === 403 ? 'Vous ne disposez pas des droits sur cette flotte.'
        : status === 404 ? 'Profil ou ressource introuvable.'
        : status === 409 ? 'Cette ressource existe déjà ou ne peut pas être modifiée.'
        : 'Opération non confirmée. Actualisez la flotte avant de réessayer.');
    } finally { this.busy.set(false); }
  }
}
