import { Component, inject, signal } from '@angular/core';

import { Accounts } from './accounts';
import { AdminDashboard } from './admin-dashboard';
import { CarrierReviews } from './carrier-reviews';
import { AuthService } from './auth.service';

type AdminSection = 'home' | 'accounts' | 'reviews';

@Component({
  selector: 'app-root',
  imports: [Accounts, AdminDashboard, CarrierReviews],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly section = signal<AdminSection>('home');
  protected readonly loginAttempted = signal(false);

  protected navigate(section: AdminSection): void {
    this.section.set(section);
    window.scrollTo({ top: 0 });
  }

  protected login(): void {
    this.loginAttempted.set(true);
    void this.auth.login();
  }
}
