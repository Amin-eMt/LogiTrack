import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, input, OnChanges, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';
import { TrackingLive } from './tracking-live';
import { isNewerPosition, Position } from './position-update';

interface NotificationItem { id: string; body: string; title: string; createdAt: string; readAt: string | null }
interface NotificationPage { items: NotificationItem[]; page: number; size: number; totalItems: number }

@Component({
  selector: 'app-workspace',
  imports: [FormsModule],
  providers: [TrackingLive],
  template: `
    @switch (section()) {
      @case ('tracking') {
        <div class="section-heading"><p class="eyebrow">EXPÉDITIONS</p><h1>Suivi de mission</h1></div>
        <section class="content-card">
          <p>Consultez la dernière position d’une expédition à laquelle vous avez accès.</p>
          <form class="inline-form" (ngSubmit)="loadPosition()">
            <label>Identifiant de l’expédition
              <input name="shipment" [(ngModel)]="shipmentId" required
                pattern="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
                placeholder="UUID de l’expédition">
            </label>
            <button [disabled]="busy()">Consulter</button>
          </form>
          @if (position(); as p) {
            <div class="assignment"><strong>Dernière position reçue</strong>
              <p>Latitude {{ p.latitude }} · Longitude {{ p.longitude }}</p>
              <small>{{ p.measuredAtUtc }}</small>
              <a class="map-link" [href]="mapUrl(p)" target="_blank" rel="noopener noreferrer">
                Ouvrir les coordonnées dans OpenStreetMap ↗
              </a>
            </div>
            <div class="line live-controls">
              <span role="status" class="badge">{{ liveLabels[live.state()] }}</span>
              @if (live.state() === 'off' || live.state() === 'error') {
                <button type="button" (click)="startLive()">Activer le direct</button>
              } @else {
                <button type="button" class="quiet" (click)="stopLive()">Arrêter le direct</button>
              }
            </div>
            @if (live.state() === 'error') {
              <p role="alert">Connexion au suivi en direct impossible. Vérifiez la passerelle et votre session.</p>
            }
          }
        </section>
      }
      @case ('notifications') {
        <div class="section-heading"><p class="eyebrow">COMPTE</p><h1>Notifications</h1></div>
        <section class="content-card">
          <div class="line"><h2>Votre activité</h2>
            <button class="quiet" [disabled]="busy()" (click)="loadNotifications()">Actualiser</button></div>
          @for (item of notifications(); track item.id) {
            <article class="resource"><strong>{{ item.title }}</strong>
              <p>{{ item.body }}</p><small>{{ item.createdAt }}</small>
              @if (!item.readAt) {
                <button class="quiet" [disabled]="busy()" (click)="markRead(item.id)">Marquer comme lue</button>
              }
            </article>
          } @empty { <p class="muted">Aucune notification affichée.</p> }
          @if (pageCount() > 1) {
            <div class="line pagination">
              <button class="quiet" [disabled]="busy() || page() === 0" (click)="changePage(-1)">Précédent</button>
              <span>Page {{ page() + 1 }} / {{ pageCount() }}</span>
              <button class="quiet" [disabled]="busy() || page() + 1 >= pageCount()" (click)="changePage(1)">Suivant</button>
            </div>
          }
        </section>
      }
    }
    @if (busy()) { <p role="status">Chargement…</p> }
    @if (error()) { <p role="alert">{{ error() }}</p> }
  `,
})
export class Workspace implements OnChanges {
  readonly section = input.required<'home' | 'shipments' | 'fleet' | 'tracking' | 'notifications' | 'accounts'>();
  readonly initialShipmentId = input('');
  private readonly http = inject(HttpClient);
  protected readonly live = inject(TrackingLive);
  protected readonly liveLabels = {
    off: 'Direct désactivé', connecting: 'Connexion au direct…', connected: 'Connecté au direct',
    reconnecting: 'Reconnexion…', error: 'Direct indisponible',
  };
  private authorizedShipmentId = '';
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly position = signal<Position | null>(null);
  protected readonly notifications = signal<NotificationItem[]>([]);
  protected readonly page = signal(0);
  protected readonly pageCount = signal(0);
  private readonly pageSize = 20;
  protected shipmentId = '';

  ngOnChanges(): void {
    void this.live.stop();
    this.authorizedShipmentId = '';
    this.error.set('');
    this.position.set(null);
    if (this.section() === 'tracking' && this.initialShipmentId()) {
      this.shipmentId = this.initialShipmentId();
      void this.loadPosition();
    }
    if (this.section() === 'notifications') {
      this.notifications.set([]);
      void this.loadNotifications();
    }
  }

  protected mapUrl(position: Position): string {
    const lat = encodeURIComponent(String(position.latitude));
    const lon = encodeURIComponent(String(position.longitude));
    return 'https://www.openstreetmap.org/?mlat=' + lat + '&mlon=' + lon + '#map=15/' + lat + '/' + lon;
  }

  protected loadPosition() {
    const id = this.shipmentId.trim();
    if (!/^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i.test(id)) return;
    void this.live.stop();
    this.authorizedShipmentId = '';
    this.position.set(null);
    return this.run(async () => {
      const position = await firstValueFrom(this.http.get<Position>(apiBase + '/api/tracking/' + id + '/current'));
      this.authorizedShipmentId = id;
      this.position.set(position);
    });
  }

  protected startLive(): void {
    const id = this.authorizedShipmentId;
    if (!id || id !== this.shipmentId.trim()) return;
    void this.live.start(id, update => {
      const current = this.position();
      if (isNewerPosition(update, current)) {
        this.position.set(update);
      }
    });
  }

  protected stopLive(): void {
    void this.live.stop();
  }

  protected loadNotifications() {
    return this.run(async () => {
      const result = await firstValueFrom(this.http.get<NotificationPage>(
        apiBase + '/api/notifications?page=' + this.page() + '&size=' + this.pageSize));
      this.notifications.set(result.items);
      this.pageCount.set(Math.ceil(result.totalItems / result.size));
    });
  }

  protected changePage(delta: number) {
    if (this.busy()) return;
    this.page.update(page => page + delta);
    void this.loadNotifications();
  }

  protected markRead(id: string) {
    return this.run(async () => {
      await firstValueFrom(this.http.put(apiBase + '/api/notifications/' + encodeURIComponent(id) + '/read', {}));
      this.notifications.update(items => items.map(item => item.id === id
        ? { ...item, readAt: new Date().toISOString() } : item));
    });
  }

  private async run(action: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try { await action(); }
    catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error.set(status === 401 ? 'Session expirée. Reconnectez-vous.'
        : status === 403 ? 'Accès refusé pour ce compte.'
        : status === 404 ? 'Ressource ou route indisponible.'
        : 'Service inaccessible. Vérifiez la passerelle et réessayez.');
    } finally { this.busy.set(false); }
  }
}
