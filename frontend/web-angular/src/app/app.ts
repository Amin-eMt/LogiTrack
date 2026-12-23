import { Component, inject, signal } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { AuthService } from './auth.service';

interface HealthResponse { status: string }
interface GpsPosition { latitude: number; longitude: number; measuredAtUtc: string }
interface NotificationRecord {
  id: string;
  title: string;
  body: string;
  createdAt: string;
  readAt: string | null;
}
interface NotificationPage { items: NotificationRecord[]; totalItems: number }

@Component({
  selector: 'app-root',
  imports: [FormsModule],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly gateway = 'http://localhost:5000';

  protected readonly services = [
    { name: 'Passerelle YARP', path: '/health' },
    { name: 'Identity & Fleet', path: '/health/identity-fleet' },
    { name: 'Shipment', path: '/health/shipment' },
    { name: 'Tracking', path: '/health/tracking' },
    { name: 'Notifications', path: '/health/notifications' },
  ];
  protected readonly health = signal<Record<string, string>>({});
  protected readonly apiStatus = signal('');
  protected readonly notifications = signal<NotificationRecord[]>([]);
  protected readonly notificationsStatus = signal('Connectez-vous, puis chargez vos notifications.');
  protected readonly gpsPosition = signal<GpsPosition | null>(null);
  protected readonly gpsStatus = signal('Saisissez un identifiant d’expédition active.');
  protected shipmentId = '';

  protected checkServices(): void {
    this.health.set(Object.fromEntries(this.services.map(service => [service.name, 'Vérification…'])));
    for (const service of this.services) {
      this.http.get<HealthResponse>(`${this.gateway}${service.path}`).subscribe({
        next: response => this.setHealth(service.name, ['healthy', 'up'].includes(response.status?.toLowerCase()) ? 'En ligne' : 'Réponse reçue'),
        error: () => this.setHealth(service.name, 'Inaccessible'),
      });
    }
  }

  protected checkApi(): void {
    this.apiStatus.set('Vérification…');
    this.http.get<HealthResponse>(`${this.gateway}/auth/check`).subscribe({
      next: () => this.apiStatus.set('Jeton accepté par la passerelle.'),
      error: error => this.apiStatus.set(this.describeError(error)),
    });
  }

  protected loadNotifications(): void {
    this.notificationsStatus.set('Chargement…');
    this.http.get<NotificationPage>(`${this.gateway}/api/notifications?page=0&size=20`).subscribe({
      next: page => {
        this.notifications.set(page.items);
        this.notificationsStatus.set(`${page.totalItems} notification(s) pour ce compte.`);
      },
      error: error => this.notificationsStatus.set(this.describeError(error)),
    });
  }

  protected markRead(id: string): void {
    this.http.put<void>(`${this.gateway}/api/notifications/${id}/read`, {}).subscribe({
      next: () => this.loadNotifications(),
      error: error => this.notificationsStatus.set(this.describeError(error)),
    });
  }

  protected loadCurrentPosition(): void {
    this.gpsPosition.set(null);
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(this.shipmentId.trim())) {
      this.gpsStatus.set('Saisissez un UUID d’expédition valide.');
      return;
    }
    this.gpsStatus.set('Recherche de la dernière position…');
    this.http.get<GpsPosition>(`${this.gateway}/api/tracking/${this.shipmentId.trim()}/current`).subscribe({
      next: position => {
        this.gpsPosition.set(position);
        this.gpsStatus.set('Dernière position reçue.');
      },
      error: error => this.gpsStatus.set(this.describeError(error)),
    });
  }

  private setHealth(name: string, value: string): void {
    this.health.update(current => ({ ...current, [name]: value }));
  }

  private describeError(error: HttpErrorResponse): string {
    if (error.status === 0) return 'Service inaccessible sur ce poste.';
    if (error.status === 401) return 'Connexion requise ou jeton expiré (401).';
    if (error.status === 403) return 'Accès refusé pour ce compte (403).';
    if (error.status === 404) return 'Aucune donnée disponible pour cette expédition (404).';
    if (error.status === 409) return 'La mission n’est pas active (409).';
    if (error.status === 503) return 'La vérification de l’affectation est indisponible (503).';
    return `Requête refusée (${error.status}).`;
  }
}
