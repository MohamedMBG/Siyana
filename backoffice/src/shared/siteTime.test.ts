import { expect, test } from 'vitest';
import { isSiteTime, siteTime, siteTimeInput, siteTimeToUtc } from './siteTime';

// The two transitions below are the 2026 Ramadan changes of the Africa/Casablanca rules of the runtime
// tz database (2026b): clocks go back on 2026-02-15 at 03:00 and forward on 2026-03-22 at 02:00. These tests
// follow that data, so a runtime that ships other 2026 rules needs the dates read again from the database.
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

test('INT04_planned time is proposed again in site time', () => {
  expect(siteTimeInput('2026-03-01T10:00:00Z')).toBe('2026-03-01T10:00');
  expect(siteTimeInput('2026-07-14T07:30:45.5Z')).toBe('2026-07-14T08:30');
});

test.each(['2026-12-25T10:00', '2028-02-29T23:59', '2026-01-01T00:00'])(
  'INT01_stop time %s is a real site date and time', (local) => {
    expect(isSiteTime(local)).toBe(true);
  },
);

test.each([
  '2026-13-01T10:00', '2026-00-10T10:00', '2026-02-31T10:00', '2027-02-29T10:00', '2026-04-31T10:00',
  '2026-12-25T24:00', '2026-12-25T10:60', '2026-12-25', '2026-12-25T10:00:30', 'Dec 25 2026 10:00', '',
])('INT01_stop time %j is not a real site date and time', (local) => {
  expect(isSiteTime(local)).toBe(false);
});
