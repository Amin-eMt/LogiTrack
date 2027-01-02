import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

interface AdminUser {
  id: string;
  email: string;
  nom?: string;
  prenom?: string;
  role: string;
}

@Component({
  selector: 'app-admin-dashboard',
  templateUrl: './admin-dashboard.html',
  styleUrl: './admin-dashboard.css',
})
export class AdminDashboard implements OnInit {
  readonly manageAccounts = output<void>();
  private readonly http = inject(HttpClient);
  protected readonly users = signal<AdminUser[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal('');

  protected readonly totalUsers = signal(0);
  protected readonly clients = signal(0);
  protected readonly carriers = signal(0);
  protected readonly administrators = signal(0);

  ngOnInit(): void {
    void this.load();
  }

  protected async refresh(): Promise<void> {
    await this.load();
  }

  protected roleLabel(role: string): string {
    return ({
      CLIENT: 'Expéditeur',
      TRANSPORTEUR: 'Transporteur',
      ADMINISTRATEUR: 'Administrateur',
    } as Record<string, string>)[role] ?? role;
  }

  protected displayName(user: AdminUser): string {
    const name = `${user.prenom ?? ''} ${user.nom ?? ''}`.trim();
    return name || user.email;
  }

  private async load(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const users = await firstValueFrom(
        this.http.get<AdminUser[]>(apiBase + '/api/utilisateurs'),
      );
      this.users.set(users);
      this.totalUsers.set(users.length);
      this.clients.set(users.filter(user => user.role === 'CLIENT').length);
      this.carriers.set(users.filter(user => user.role === 'TRANSPORTEUR').length);
      this.administrators.set(users.filter(user => user.role === 'ADMINISTRATEUR').length);
    } catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error.set(status === 401
        ? 'Votre session a expiré. Reconnectez-vous pour consulter le tableau de bord.'
        : status === 403
          ? 'Votre compte ne dispose pas des droits administrateur.'
          : 'Les indicateurs ne sont pas disponibles. Vérifiez la connexion aux services.');
      this.users.set([]);
      this.totalUsers.set(0);
      this.clients.set(0);
      this.carriers.set(0);
      this.administrators.set(0);
    } finally {
      this.loading.set(false);
    }
  }
}
