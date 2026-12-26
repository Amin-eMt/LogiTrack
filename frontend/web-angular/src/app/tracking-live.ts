import { DestroyRef, inject, Injectable, signal } from '@angular/core';
import { HubConnection, HubConnectionBuilder, HubConnectionState, LogLevel } from '@microsoft/signalr';
import { AuthService } from './auth.service';
import { apiBase } from './runtime';
import { isPositionUpdate, Position } from './position-update';

type LiveState = 'off' | 'connecting' | 'connected' | 'reconnecting' | 'error';

@Injectable()
export class TrackingLive {
  private readonly auth = inject(AuthService);
  private connection?: HubConnection;
  private generation = 0;
  readonly state = signal<LiveState>('off');

  constructor() {
    inject(DestroyRef).onDestroy(() => { void this.stop(); });
  }

  async start(shipmentId: string, onPosition: (position: Position) => void): Promise<void> {
    await this.stop();
    if (!this.auth.accessToken()) {
      this.state.set('error');
      return;
    }
    const generation = ++this.generation;
    const connection = new HubConnectionBuilder()
      .withUrl(apiBase + '/hubs/tracking', { accessTokenFactory: () => this.auth.accessToken() })
      .withAutomaticReconnect([0, 2000, 10000, 30000])
      .configureLogging(LogLevel.None)
      .build();
    this.connection = connection;
    connection.on('PositionUpdated', (payload: unknown) => {
      if (generation !== this.generation || !isPositionUpdate(payload)) return;
      if (payload.shipmentId.toLowerCase() === shipmentId.toLowerCase()) onPosition(payload);
    });
    connection.onreconnecting(() => {
      if (generation === this.generation) this.state.set('reconnecting');
    });
    connection.onreconnected(() => {
      if (generation === this.generation) this.state.set('connected');
    });
    connection.onclose(() => {
      if (generation === this.generation) this.state.set('error');
    });
    this.state.set('connecting');
    try {
      await connection.start();
      if (generation === this.generation) this.state.set('connected');
      else await connection.stop();
    } catch {
      if (generation === this.generation) this.state.set('error');
    }
  }

  async stop(): Promise<void> {
    ++this.generation;
    const connection = this.connection;
    this.connection = undefined;
    this.state.set('off');
    if (connection && connection.state !== HubConnectionState.Disconnected) {
      try { await connection.stop(); } catch { /* Connection already closed. */ }
    }
  }
}
