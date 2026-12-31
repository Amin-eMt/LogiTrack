import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { apiBase } from './runtime';

interface CarrierRegistration {
  id: string;
  email: string;
  status: string;
  createdAt: string;
}
interface SpringPage<T> {
  content: T[];
  totalElements: number;
  number: number;
  totalPages: number;
}

@Component({
  selector: 'app-carrier-reviews',
  template: `
    <section class="review-page">
      <header class="review-heading">
        <div><p class="eyebrow">VALIDATION DES COMPTES</p><h1>Dossiers transporteurs</h1>
          <p>Examinez les justificatifs avant d’activer l’accès transporteur.</p></div>
        <button class="refresh" [disabled]="busy()" (click)="load()">↻ Actualiser</button>
      </header>
      <div class="review-summary"><span class="summary-icon">✓</span><div><strong>{{ total() }} dossier(s) en attente</strong>
        <small>Les comptes restent désactivés jusqu’à votre décision.</small></div></div>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      @if (notice()) { <p class="notice" role="status">{{ notice() }}</p> }
      @if (busy() && items().length === 0) { <section class="empty">Chargement des dossiers…</section> }
      @else if (items().length === 0 && !error()) { <section class="empty"><span>✓</span><h2>Tout est à jour</h2><p>Aucune demande transporteur n’attend de validation.</p></section> }
      @else {
        <section class="review-list" aria-label="Demandes à examiner">
          @for (item of items(); track item.id) {
            <article class="review-card">
              <div class="card-top"><div class="avatar">{{ initials(item.email) }}</div><div class="identity"><h2>{{ item.email }}</h2><p>Demande reçue le {{ date(item.createdAt) }}</p></div><span class="pending">En attente</span></div>
              <div class="details"><span><small>Référence dossier</small><strong>{{ item.id }}</strong></span><span><small>Statut du compte</small><strong>Non activé</strong></span></div>
              <div class="card-actions"><button class="document" [disabled]="busy()" (click)="download(item)">↗ Consulter le justificatif</button><span class="action-spacer"></span>
                <button class="reject" [disabled]="busy()" (click)="decide(item, false)">Refuser</button>
                <button class="approve" [disabled]="busy()" (click)="decide(item, true)">Approuver le compte</button></div>
            </article>
          }
        </section>
        @if (pages() > 1) { <nav class="pagination" aria-label="Pagination"><button [disabled]="page() === 0 || busy()" (click)="change(-1)">← Précédent</button><span>Page {{ page() + 1 }} / {{ pages() }}</span><button [disabled]="page() + 1 >= pages() || busy()" (click)="change(1)">Suivant →</button></nav> }
      }
    </section>
  `,
  styles: [`
    :host{display:block;color:#102f42}.review-page{display:grid;gap:20px}.review-heading{display:flex;align-items:flex-end;justify-content:space-between;gap:18px}.eyebrow{margin:0 0 7px;color:#087b71;font-size:11px;font-weight:800;letter-spacing:1.3px}.review-heading h1{margin:0;color:#102f42;font-size:clamp(28px,4vw,40px);letter-spacing:-.04em}.review-heading p:not(.eyebrow){margin:8px 0 0;color:#627b88}.refresh,.pagination button{border:1px solid #d8e4e8;border-radius:10px;background:#fff;color:#075e56;padding:11px 15px;font:inherit;font-weight:700;cursor:pointer}.review-summary{display:flex;align-items:center;gap:14px;padding:17px 20px;background:#e7f5f0;border:1px solid #c9e8dc;border-radius:14px}.summary-icon{width:42px;height:42px;border-radius:12px;background:#c9eee0;color:#087b71;display:grid;place-items:center;font-size:22px;font-weight:800}.review-summary div{display:grid;gap:4px}.review-summary small,.identity p{color:#657e89}.review-list{display:grid;gap:14px}.review-card,.empty{background:#fff;border:1px solid #dce5e9;border-radius:16px;padding:20px;box-shadow:0 8px 24px #17394b08}.card-top{display:flex;align-items:center;gap:13px}.avatar{width:46px;height:46px;display:grid;place-items:center;border-radius:14px;background:#e0f3ed;color:#087b71;font-weight:800}.identity{flex:1;min-width:0}.identity h2{margin:0;font-size:17px;overflow-wrap:anywhere}.identity p{margin:5px 0 0;font-size:13px}.pending{border-radius:999px;background:#fff2df;color:#98622c;padding:7px 11px;font-size:12px;font-weight:800}.details{display:flex;gap:40px;padding:18px 0;margin:17px 0;border-top:1px solid #edf1f2;border-bottom:1px solid #edf1f2}.details span{display:grid;gap:5px}.details small{color:#718894}.details strong{font-size:13px;overflow-wrap:anywhere}.card-actions{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.card-actions button{padding:10px 13px;border-radius:9px;font:inherit;font-size:13px;font-weight:750;cursor:pointer}.document{border:1px solid #cddfe2;background:#f4f8f8;color:#075e56}.reject{border:1px solid #e5c6c0;background:#fff;color:#9b3f34}.approve{border:0;background:#087b71;color:#fff}.action-spacer{flex:1}.card-actions button:disabled,.refresh:disabled{opacity:.55;cursor:wait}.empty{text-align:center;padding:48px 20px;color:#627b88}.empty span{color:#087b71;font-size:32px}.empty h2{margin:10px 0;color:#102f42}.error{padding:12px 14px;background:#fff1ef;color:#9b3f34;border-radius:10px}.notice{padding:12px 14px;background:#e9f7ef;color:#16683b;border-radius:10px}.pagination{display:flex;align-items:center;justify-content:center;gap:16px}.pagination span{color:#607984;font-weight:650}@media(max-width:650px){.review-heading{align-items:flex-start;flex-direction:column}.details{flex-direction:column;gap:14px}.action-spacer{display:none}.card-actions{align-items:stretch}.card-actions button{flex:1}}
  `],
})
export class CarrierReviews implements OnInit {
  private readonly http = inject(HttpClient);
  protected readonly items = signal<CarrierRegistration[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly notice = signal('');
  protected readonly page = signal(0);
  protected readonly pages = signal(0);
  protected readonly total = signal(0);
  private readonly endpoint = apiBase + '/api/admin/carrier-registrations';

  ngOnInit(): void { void this.load(); }

  protected async load(): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true); this.error.set('');
    try {
      const result = await firstValueFrom(this.http.get<SpringPage<CarrierRegistration>>(
        this.endpoint, { params: { page: this.page(), size: 20 } },
      ));
      this.items.set(result.content ?? []); this.pages.set(result.totalPages ?? 0); this.total.set(result.totalElements ?? 0);
    } catch (error) { this.showError(error); }
    finally { this.busy.set(false); }
  }

  protected async decide(item: CarrierRegistration, approve: boolean): Promise<void> {
    if (!approve && !window.confirm(`Refuser la demande de ${item.email} ?`)) return;
    this.busy.set(true); this.error.set(''); this.notice.set('');
    try {
      await firstValueFrom(this.http.post(`${this.endpoint}/${encodeURIComponent(item.id)}/${approve ? 'approve' : 'reject'}`, {}));
      this.notice.set(approve ? `Le compte ${item.email} est approuvé et activé.` : `La demande de ${item.email} est refusée.`);
      await this.loadAfterDecision();
    } catch (error) { this.showError(error); }
    finally { this.busy.set(false); }
  }

  protected async download(item: CarrierRegistration): Promise<void> {
    this.busy.set(true); this.error.set('');
    try {
      const blob = await firstValueFrom(this.http.get(`${this.endpoint}/${encodeURIComponent(item.id)}/document`, { responseType: 'blob' }));
      const url = URL.createObjectURL(blob); const anchor = document.createElement('a');
      anchor.href = url; anchor.download = `justificatif-${item.id}`; anchor.click(); URL.revokeObjectURL(url);
    } catch (error) { this.showError(error); }
    finally { this.busy.set(false); }
  }

  protected change(delta: number): void { this.page.update(value => value + delta); void this.load(); }
  protected initials(email: string): string { return email.slice(0, 2).toUpperCase(); }
  protected date(value: string): string { const d = new Date(value); return Number.isNaN(d.valueOf()) ? 'date indisponible' : new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short' }).format(d); }

  private async loadAfterDecision(): Promise<void> {
    const result = await firstValueFrom(this.http.get<SpringPage<CarrierRegistration>>(this.endpoint, { params: { page: this.page(), size: 20 } }));
    this.items.set(result.content ?? []); this.pages.set(result.totalPages ?? 0); this.total.set(result.totalElements ?? 0);
  }
  private showError(error: unknown): void {
    const status = error instanceof HttpErrorResponse ? error.status : 0;
    this.error.set(status === 401 ? 'Session expirée. Reconnectez-vous.' : status === 403 ? 'Accès administrateur requis.' : status === 404 ? 'Le dossier ou son justificatif est introuvable.' : status === 409 ? 'Le dossier a déjà été traité ou son état a changé.' : status === 503 ? 'Keycloak est indisponible. Réessayez plus tard.' : 'Impossible de charger ou traiter le dossier. Vérifiez la gateway et le service Identity & Fleet.');
  }
}
