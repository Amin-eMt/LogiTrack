import { Component, inject, signal } from '@angular/core';
import { Shipments } from './shipments';
import { apiBase } from './runtime';
import { HttpClient } from '@angular/common/http';
import { AuthService } from './auth.service';
import { Workspace } from './workspace';
import { Fleet } from './fleet';
import { Accounts } from './accounts';
import { AdminDashboard } from './admin-dashboard';

type Section = 'home' | 'shipments' | 'tracking' | 'notifications' | 'fleet' | 'accounts';

@Component({
  selector: 'app-root',
  imports: [Shipments, Workspace, Fleet, Accounts, AdminDashboard],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  protected readonly apiStatus = signal('');
  protected readonly gateway = apiBase !== window.location.origin;
  protected readonly section = signal<Section>('home');
  protected readonly trackingId = signal('');
  protected readonly loginAttempted = signal(false);
  protected readonly links: { id: Section; label: string; short: string }[] = [
    { id: 'home', label: 'Accueil', short: '01' },
    { id: 'shipments', label: 'Demandes et offres', short: '02' },
    { id: 'fleet', label: 'Flotte', short: '03' },
    { id: 'tracking', label: 'Suivi de mission', short: '04' },
    { id: 'notifications', label: 'Notifications', short: '05' },
    { id: 'accounts', label: 'Utilisateurs', short: '06' },
  ];

  protected navigate(section: Section): void {
    this.section.set(section);
    window.scrollTo({ top: 0 });
  }

  protected login(): void {
    this.loginAttempted.set(true);
    void this.auth.login();
  }

  protected register(): void {
    void this.auth.register();
  }

  protected trackShipment(id: string): void {
    this.trackingId.set(id);
    this.navigate('tracking');
  }

  protected checkApi(): void {
    this.http.get<{ status: string }>(apiBase + '/auth/check').subscribe({
      next: response => this.apiStatus.set(response.status),
      error: () => this.apiStatus.set('La passerelle a refusé la requête ou est inaccessible.'),
    });
  }
}
