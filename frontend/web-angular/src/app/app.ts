import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { AuthService } from './auth.service';

@Component({
  selector: 'app-root',
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  protected readonly apiStatus = signal('');

  protected checkApi(): void {
    this.http.get<{ status: string }>('http://localhost:5000/auth/check').subscribe({
      next: response => this.apiStatus.set(response.status),
      error: () => this.apiStatus.set('La passerelle a refusé la requête ou est inaccessible.'),
    });
  }
}
