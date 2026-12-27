import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { apiBase } from './runtime';

export interface RequestInput {
  origin: string;
  destination: string;
  goodsDescription: string;
  weightKg: number | null;
}

export interface ShipmentRequest extends RequestInput {
  id: string;
  status: string;
  createdAt: string;
}

export interface Offer {
  id: string;
  carrierUserId: string;
  price: number;
  estimatedDeliveryDays: number;
  status: string;
}

export interface Assignment {
  id: string;
  acceptedOfferId: string;
  vehiclePlate: string;
  driverUserId: string;
  status: string;
}

export interface CarrierRegistration {
  subject: string;
  carrierId: string;
  vehicleId: string | null;
}

@Injectable({ providedIn: 'root' })
export class ShipmentService {
  private readonly http = inject(HttpClient);
  private readonly base = apiBase + '/api/shipments';
  private readonly requests = this.base + '/requests';

  list(clientId?: string) {
    const path = clientId ? '/client/' + encodeURIComponent(clientId) : '';
    return this.http.get<ShipmentRequest[]>(this.requests + path);
  }

  create(input: RequestInput, clientUserId: string) {
    return this.http.post<ShipmentRequest>(this.requests, { ...input, clientUserId });
  }

  offers(requestId: string) {
    return this.http.get<Offer[]>(this.requests + '/' + requestId + '/offers');
  }

  carrierRegistration() {
    return this.http.get<CarrierRegistration>(apiBase + '/api/transporteurs/onboarding');
  }

  submit(requestId: string, carrierUserId: string, price: number, estimatedDeliveryDays: number) {
    return this.http.post<Offer>(this.requests + '/' + requestId + '/offers', {
      requestId, carrierUserId, price, estimatedDeliveryDays,
    });
  }

  accept(offerId: string) {
    return this.http.post<Assignment>(this.base + '/offers/' + offerId + '/accept', null);
  }

  assignment(requestId: string) {
    return this.http.get<Assignment>(this.base + '/' + requestId + '/assignment');
  }
}
