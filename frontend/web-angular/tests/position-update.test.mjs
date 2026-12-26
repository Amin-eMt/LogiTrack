import test from 'node:test';
import assert from 'node:assert/strict';
import { isNewerPosition, isPositionUpdate } from '../src/app/position-update.ts';

const position = {
  shipmentId: '00000000-0000-0000-0000-000000000001',
  latitude: 33.57, longitude: -7.59, measuredAtUtc: '2026-12-23T10:00:00Z',
};

test('accepts valid GPS updates including boundary coordinates', () => {
  assert.equal(isPositionUpdate(position), true);
  assert.equal(isPositionUpdate({ ...position, latitude: 90, longitude: -180 }), true);
});

test('rejects malformed GPS updates', () => {
  for (const value of [null, {}, { ...position, shipmentId: null },
    { ...position, latitude: 91 }, { ...position, longitude: -181 },
    { ...position, latitude: NaN }, { ...position, measuredAtUtc: 'invalid' }]) {
    assert.equal(isPositionUpdate(value), false);
  }
});

test('only newer measurements replace the displayed position', () => {
  assert.equal(isNewerPosition(position, null), true);
  assert.equal(isNewerPosition(position, position), false);
  assert.equal(isNewerPosition({ ...position, measuredAtUtc: '2026-12-23T10:01:00Z' }, position), true);
  assert.equal(isNewerPosition({ ...position, measuredAtUtc: '2026-12-23T09:59:00Z' }, position), false);
});
