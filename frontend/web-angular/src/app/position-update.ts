export interface Position {
  latitude: number;
  longitude: number;
  measuredAtUtc: string;
}

export function isPositionUpdate(value: unknown): value is Position & { shipmentId: string } {
  if (!value || typeof value !== 'object') return false;
  const p = value as Record<string, unknown>;
  return typeof p['shipmentId'] === 'string'
    && typeof p['latitude'] === 'number' && Number.isFinite(p['latitude']) && Math.abs(p['latitude']) <= 90
    && typeof p['longitude'] === 'number' && Number.isFinite(p['longitude']) && Math.abs(p['longitude']) <= 180
    && typeof p['measuredAtUtc'] === 'string' && Number.isFinite(Date.parse(p['measuredAtUtc']));
}

export function isNewerPosition(next: Position, current: Position | null): boolean {
  return Number.isFinite(Date.parse(next.measuredAtUtc))
    && (!current || Date.parse(next.measuredAtUtc) > Date.parse(current.measuredAtUtc));
}
