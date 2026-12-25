import { expect, test } from 'vitest';
import { siteTime, siteTimeToUtc } from './siteTime';

test('INT01_stop time typed during the Ramadan offset is sent in UTC', () => {
  expect(siteTimeToUtc('2026-03-01T10:00')).toBe('2026-03-01T10:00:00.000Z');
});

test('INT01_stop time repeated when the site clock goes back is read as its first occurrence', () => {
  expect(siteTimeToUtc('2026-02-15T02:30')).toBe('2026-02-15T01:30:00.000Z');
  expect(siteTime('2026-02-15T01:30:00.000Z')).toBe('15/02/2026 02:30');
});

test('INT01_stop time skipped when the site clock goes forward moves forward by the gap', () => {
  expect(siteTimeToUtc('2026-03-22T02:30')).toBe('2026-03-22T02:30:00.000Z');
  expect(siteTime('2026-03-22T02:30:00.000Z')).toBe('22/03/2026 03:30');
});
