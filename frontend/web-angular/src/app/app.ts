import { Component, computed, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { AuthService } from './auth.service';
import {
  GpsPosition, LogiTrackApiService, NotificationRecord, Offer, Shipment,
  ShipmentRequest,
} from './logitrack-api.service';

type View = 'home' | 'requests' | 'tracking' | 'notifications';
type RequestScope = 'mine' | 'open';
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

@Component({
  selector: 'app-root',
  imports: [FormsModule],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(LogiTrackApiService);

  protected readonly view = signal<View>('home');
  protected readonly isClient = computed(() => this.auth.hasRole('client'));
  protected readonly isCarrier = computed(() => this.auth.hasRole('carrier') || this.auth.hasRole('transporteur'));
  protected readonly isDriver = computed(() => this.auth.hasRole('driver') || this.auth.hasRole('chauffeur'));
  protected readonly requestScope = signal<RequestScope>('open');
  protected readonly requests = signal<ShipmentRequest[]>([]);
  protected readonly requestsStatus = signal('');
  protected readonly selectedRequest = signal<ShipmentRequest | null>(null);
  protected readonly offers = signal<Offer[]>([]);
  protected readonly offersStatus = signal('');
  protected readonly selectedOffer = signal<Offer | null>(null);
  protected readonly createdShipment = signal<Shipment | null>(null);
  protected readonly notifications = signal<NotificationRecord[]>([]);
  protected readonly notificationsStatus = signal('');
  protected readonly gpsPosition = signal<GpsPosition | null>(null);
  protected readonly trackingStatus = signal('');
  protected readonly busy = signal(false);

  protected requestForm = { origin: '', destination: '', goodsDescription: '', weightKg: 1 };
  protected offerForm = { price: 1, estimatedDeliveryDays: 1 };
  protected assignmentForm = { driverUserId: '', vehiclePlate: '' };
  protected shipmentId = '';
  protected positionForm = { latitude: 0, longitude: 0 };

  protected navigate(target: View): void {
    this.view.set(target);
    if (!this.auth.authenticated()) return;
    if (target === 'requests') this.refreshRequests();
    if (target === 'notifications') this.refreshNotifications();
  }

  protected setRequestScope(scope: RequestScope): void {
    this.requestScope.set(scope);
    this.selectedRequest.set(null);
    this.refreshRequests();
  }

  protected refreshRequests(): void {
    if (!this.auth.authenticated()) return;
    const scope = this.requestScope();
    if (scope === 'mine' && !this.auth.subject()) return;
    this.requestsStatus.set('Chargement des demandes…');
    this.api.listRequests(scope, this.auth.subject()).subscribe({
      next: items => {
        this.requests.set(items);
        this.requestsStatus.set(`${items.length} demande(s) trouvée(s).`);
      },
      error: error => this.requestsStatus.set(this.describeError(error)),
    });
  }

  protected createRequest(): void {
    const subject = this.auth.subject();
    if (!this.isClient() || !subject) return;
    const origin = this.requestForm.origin.trim();
    const destination = this.requestForm.destination.trim();
    const goodsDescription = this.requestForm.goodsDescription.trim();
    const weightKg = Number(this.requestForm.weightKg);
    if (!origin || !destination || !goodsDescription || !Number.isInteger(weightKg) || weightKg <= 0) {
      this.requestsStatus.set('Renseignez le trajet, la marchandise et un poids positif.');
      return;
    }
    this.busy.set(true);
    this.api.createRequest({ clientUserId: subject, origin, destination, goodsDescription, weightKg }).subscribe({
      next: created => {
        this.busy.set(false);
        this.requestForm = { origin: '', destination: '', goodsDescription: '', weightKg: 1 };
        this.requestScope.set('mine');
        this.requestsStatus.set(`Demande ${created.id} créée.`);
        this.refreshRequests();
      },
      error: error => {
        this.busy.set(false);
        this.requestsStatus.set(this.describeError(error));
      },
    });
  }

  protected selectRequest(request: ShipmentRequest): void {
    this.selectedRequest.set(request);
    this.selectedOffer.set(null);
    this.createdShipment.set(null);
    this.offers.set([]);
    this.offersStatus.set('Chargement des offres…');
    this.api.listOffers(request.id).subscribe({
      next: offers => {
        this.offers.set(offers);
        this.offersStatus.set(`${offers.length} offre(s) pour cette demande.`);
      },
      error: error => this.offersStatus.set(this.describeError(error)),
    });
  }

  protected createOffer(): void {
    const request = this.selectedRequest();
    const subject = this.auth.subject();
    const price = Number(this.offerForm.price);
    const days = Number(this.offerForm.estimatedDeliveryDays);
    if (!this.isCarrier() || !request || !subject) return;
    if (price <= 0 || !Number.isInteger(days) || days <= 0) {
      this.offersStatus.set('Indiquez un prix et un délai positifs.');
      return;
    }
    this.busy.set(true);
    this.api.createOffer(request.id, { carrierUserId: subject, price, estimatedDeliveryDays: days }).subscribe({
      next: () => {
        this.busy.set(false);
        this.offerForm = { price: 1, estimatedDeliveryDays: 1 };
        this.selectRequest(request);
      },
      error: error => {
        this.busy.set(false);
        this.offersStatus.set(this.describeError(error));
      },
    });
  }

  protected chooseOffer(offer: Offer): void {
    this.selectedOffer.set(offer);
    this.createdShipment.set(null);
  }

  protected acceptOffer(): void {
    const offer = this.selectedOffer();
    const request = this.selectedRequest();
    if (!this.isClient() || !offer || !request || request.clientUserId !== this.auth.subject()) return;
    const driverUserId = this.assignmentForm.driverUserId.trim();
    const vehiclePlate = this.assignmentForm.vehiclePlate.trim();
    if (!driverUserId || !vehiclePlate) {
      this.offersStatus.set('Renseignez le chauffeur et l’immatriculation prévus pour cette offre.');
      return;
    }
    this.busy.set(true);
    this.api.acceptOffer(offer.id, { driverUserId, vehiclePlate }).subscribe({
      next: shipment => {
        this.busy.set(false);
        this.createdShipment.set(shipment);
        this.shipmentId = shipment.id;
        this.offersStatus.set('Offre acceptée et expédition affectée.');
        this.refreshRequests();
      },
      error: error => {
        this.busy.set(false);
        this.offersStatus.set(this.describeError(error));
      },
    });
  }

  protected startMission(): void {
    if (!this.isDriver() || !this.validShipmentId()) return;
    this.busy.set(true);
    this.api.startMission(this.shipmentId.trim()).subscribe({
      next: () => {
        this.busy.set(false);
        this.trackingStatus.set('Mission démarrée par le chauffeur affecté.');
      },
      error: error => {
        this.busy.set(false);
        this.trackingStatus.set(this.describeError(error));
      },
    });
  }

  protected sendPosition(): void {
    if (!this.isDriver() || !this.validShipmentId()) return;
    const latitude = Number(this.positionForm.latitude);
    const longitude = Number(this.positionForm.longitude);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
      this.trackingStatus.set('Coordonnées invalides : latitude −90 à 90, longitude −180 à 180.');
      return;
    }
    this.busy.set(true);
    this.api.recordPosition(this.shipmentId.trim(), { latitude, longitude, measuredAtUtc: new Date().toISOString() }).subscribe({
      next: () => {
        this.busy.set(false);
        this.trackingStatus.set('Position enregistrée.');
        this.loadCurrentPosition();
      },
      error: error => {
        this.busy.set(false);
        this.trackingStatus.set(this.describeError(error));
      },
    });
  }

  protected loadCurrentPosition(): void {
    if (!this.validShipmentId()) return;
    this.gpsPosition.set(null);
    this.trackingStatus.set('Chargement de la dernière position…');
    this.api.currentPosition(this.shipmentId.trim()).subscribe({
      next: position => {
        this.gpsPosition.set(position);
        this.trackingStatus.set('Dernière position reçue.');
      },
      error: error => this.trackingStatus.set(this.describeError(error)),
    });
  }

  protected refreshNotifications(): void {
    if (!this.auth.authenticated()) return;
    this.notificationsStatus.set('Chargement des notifications…');
    this.api.listNotifications().subscribe({
      next: page => {
        this.notifications.set(page.items);
        this.notificationsStatus.set(`${page.totalItems} notification(s) pour ce compte.`);
      },
      error: error => this.notificationsStatus.set(this.describeError(error)),
    });
  }

  protected markRead(id: string): void {
    this.api.markNotificationRead(id).subscribe({
      next: () => this.refreshNotifications(),
      error: error => this.notificationsStatus.set(this.describeError(error)),
    });
  }

  private validShipmentId(): boolean {
    if (uuidPattern.test(this.shipmentId.trim())) return true;
    this.trackingStatus.set('Saisissez un identifiant d’expédition UUID valide.');
    return false;
  }

  private describeError(error: HttpErrorResponse): string {
    if (error.status === 0) return 'La passerelle API est inaccessible sur ce poste.';
    if (error.status === 401) return 'Votre session a expiré. Reconnectez-vous (401).';
    if (error.status === 403) return 'Ce compte n’est pas autorisé à effectuer cette action (403).';
    if (error.status === 404) return 'Ressource introuvable ou non accessible (404).';
    if (error.status === 409) return 'Cette action est incompatible avec l’état actuel (409).';
    if (error.status === 503) return 'Un service nécessaire est indisponible (503).';
    return `La requête a échoué (${error.status}).`;
  }
}
