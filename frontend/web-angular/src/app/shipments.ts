import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { firstValueFrom } from 'rxjs';
import { Assignment, Offer, ShipmentRequest, ShipmentService } from './shipment.service';

@Component({
  selector: 'app-shipments',
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './shipments.html',
})
export class Shipments implements OnInit {
  readonly trackShipment = output<string>();
  readonly actor = input.required<{ id: string; client: boolean; carrier: boolean }>();
  private readonly api = inject(ShipmentService);
  protected readonly requests = signal<ShipmentRequest[]>([]);
  protected readonly search = signal('');
  protected readonly statusFilter = signal('');
  protected readonly filteredRequests = computed(() => {
    const search = this.search().trim().toLocaleLowerCase();
    return this.requests().filter(row =>
      (!this.statusFilter() || row.status === this.statusFilter()) &&
      (!search || [row.origin, row.destination, row.goodsDescription].some(value =>
        value.toLocaleLowerCase().includes(search))));
  });
  protected readonly openCount = computed(() => this.requests().filter(row => row.status === 'OPEN').length);
  protected readonly acceptedCount = computed(() => this.requests().filter(row => row.status === 'ACCEPTED').length);
  protected readonly selected = signal<ShipmentRequest | null>(null);
  protected readonly offers = signal<Offer[]>([]);
  protected readonly assignment = signal<Assignment | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly creating = signal(false);
  protected readonly accepting = signal('');
  protected readonly clientView = signal(false);
  protected draft = { origin: '', destination: '', goodsDescription: '', weightKg: null as number | null };
  protected price: number | null = null;
  protected days: number | null = null;
  protected readonly labels: Record<string, string> = {
    OPEN: 'Ouverte', ACCEPTED: 'Acceptée', PENDING: 'En attente', REJECTED: 'Refusée',
    ASSIGNED: 'Affectée', CANCELLED: 'Annulée', DELIVERED: 'Livrée', IN_TRANSIT: 'En transit',
  };

  ngOnInit() {
    this.clientView.set(this.actor().client);
    this.refresh();
  }

  protected switchView() {
    this.clientView.update(value => !value);
    this.requests.set([]);
    this.refresh();
  }

  protected refresh() {
    this.creating.set(false);
    this.selected.set(null);
    return this.run(async () => {
      const rows = await firstValueFrom(this.api.list(this.clientView() ? this.actor().id : undefined));
      this.requests.set(rows.sort((a, b) => b.createdAt.localeCompare(a.createdAt)));
    });
  }

  protected open(row: ShipmentRequest) {
    this.creating.set(false);
    this.accepting.set('');
    this.price = this.days = null;
    this.selected.set(row);
    this.offers.set([]);
    this.assignment.set(null);
    return this.run(async () => {
      const offers = await firstValueFrom(this.api.offers(row.id));
      this.offers.set(this.clientView() ? offers : offers.filter(o => o.carrierUserId === this.actor().id));
      if (row.status === 'ACCEPTED') {
        this.assignment.set(await firstValueFrom(this.api.assignment(row.id)));
      }
    });
  }

  protected create() {
    return this.run(async () => {
      const row = await firstValueFrom(this.api.create({
        ...this.draft, origin: this.draft.origin.trim(), destination: this.draft.destination.trim(),
        goodsDescription: this.draft.goodsDescription.trim(),
      }, this.actor().id));
      this.draft = { origin: '', destination: '', goodsDescription: '', weightKg: null };
      this.requests.update(rows => [row, ...rows]);
      this.creating.set(false);
      this.notice.set('Demande publiée.');
    });
  }

  protected submit(row: ShipmentRequest) {
    if (!this.price || !this.days) return;
    return this.run(async () => {
      try {
        const registration = await firstValueFrom(this.api.carrierRegistration());
        if (registration.subject !== this.actor().id || !registration.vehicleId) {
          this.error.set('Complétez votre inscription et votre véhicule dans Flotte avant de proposer une offre.');
          return;
        }
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 404) {
          this.error.set('Complétez votre inscription et votre véhicule dans Flotte avant de proposer une offre.');
          return;
        }
        throw error;
      }
      const offer = await firstValueFrom(this.api.submit(row.id, this.actor().id, this.price!, this.days!));
      this.offers.update(rows => [...rows, offer]);
      this.price = this.days = null;
      this.notice.set('Offre envoyée.');
    });
  }

  protected accept(row: ShipmentRequest, offer: Offer) {
    return this.run(async () => {
      const result = await firstValueFrom(this.api.accept(offer.id));
      const updated = { ...row, status: 'ACCEPTED' };
      this.requests.update(rows => rows.map(r => r.id === row.id ? updated : r));
      this.selected.set(updated);
      this.assignment.set(result);
      this.accepting.set('');
      this.offers.update(rows => rows.map(o => o.id === offer.id ? { ...o, status: 'ACCEPTED' } : o));
      this.notice.set('Offre acceptée.');
    });
  }

  private async run(action: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    try {
      await action();
    } catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      const messages: Record<number, string> = {
        400: 'Vérifiez les champs du formulaire.',
        401: 'Jeton refusé. Vérifiez votre connexion et les audiences Keycloak.',
        403: 'Vous ne disposez pas des droits nécessaires.',
        404: 'Ressource introuvable. Actualisez les demandes.',
        409: error instanceof HttpErrorResponse && typeof error.error?.message === 'string'
          && error.error.message.length <= 160 ? error.error.message
          : 'Conflit de réservation ou demande déjà traitée. Actualisez les données.',
      };
      this.error.set(messages[status] ?? 'Opération non confirmée. Vérifiez les données avant de réessayer.');
    } finally {
      this.busy.set(false);
    }
  }
}
