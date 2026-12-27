import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

export interface ShipmentRequest {
  id: string;
  clientUserId: string;
  origin: string;
  destination: string;
  goodsDescription: string;
  weightKg: number;
  status: string;
  createdAt: string;
}

export interface Offer {
  id: string;
  carrierUserId: string;
  requestId: string;
  price: number;
  estimatedDeliveryDays: number;
  status: string;
}

export interface Shipment {
  id: string;
  requestId: string;
  acceptedOfferId: string;
  driverUserId: string;
  vehiclePlate: string;
  status: string;
}

export interface GpsPosition {
  latitude: number;
  longitude: number;
  measuredAtUtc: string;
}

export interface NotificationRecord {
  id: string;
  type: string;
  title: string;
  body: string;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationPage {
  items: NotificationRecord[];
  page: number;
  size: number;
  totalItems: number;
}

@Injectable({ providedIn: 'root' })
export class LogiTrackApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = 'http://localhost:5000';

  listRequests(scope: 'mine' | 'open', subject: string) {
    const path = scope === 'mine'
      ? `/api/shipments/requests/client/${encodeURIComponent(subject)}`
      : '/api/shipments/requests';
    return this.http.get<ShipmentRequest[]>(`${this.baseUrl}${path}`);
  }

  createRequest(input: { clientUserId: string; origin: string; destination: string; goodsDescription: string; weightKg: number }) {
    return this.http.post<ShipmentRequest>(`${this.baseUrl}/api/shipments/requests`, input);
  }

  listOffers(requestId: string) {
    return this.http.get<Offer[]>(`${this.baseUrl}/api/shipments/requests/${encodeURIComponent(requestId)}/offers`);
  }

  createOffer(requestId: string, input: { carrierUserId: string; price: number; estimatedDeliveryDays: number }) {
    return this.http.post<Offer>(`${this.baseUrl}/api/shipments/requests/${encodeURIComponent(requestId)}/offers`, { ...input, requestId });
  }

  acceptOffer(offerId: string, input: { driverUserId: string; vehiclePlate: string }) {
    return this.http.post<Shipment>(`${this.baseUrl}/api/shipments/offers/${encodeURIComponent(offerId)}/accept`, input);
  }

  startMission(shipmentId: string) {
    return this.http.post<void>(`${this.baseUrl}/api/tracking/${encodeURIComponent(shipmentId)}/start`, {});
  }

  recordPosition(shipmentId: string, position: GpsPosition) {
    return this.http.post<void>(`${this.baseUrl}/api/tracking/${encodeURIComponent(shipmentId)}/positions`, position);
  }

  currentPosition(shipmentId: string) {
    return this.http.get<GpsPosition>(`${this.baseUrl}/api/tracking/${encodeURIComponent(shipmentId)}/current`);
  }

  listNotifications() {
    return this.http.get<NotificationPage>(`${this.baseUrl}/api/notifications?page=0&size=20`);
  }

  markNotificationRead(id: string) {
    return this.http.put<void>(`${this.baseUrl}/api/notifications/${encodeURIComponent(id)}/read`, {});
  }
}
