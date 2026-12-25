// Instants are stored in UTC; the site time zone applies only to what the user reads and types.
const siteZone = 'Africa/Casablanca';

const display = new Intl.DateTimeFormat('fr-FR', { timeZone: siteZone, dateStyle: 'short', timeStyle: 'short' });

const wallClock = new Intl.DateTimeFormat('en-US', {
  timeZone: siteZone, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric',
  hour: 'numeric', minute: 'numeric', second: 'numeric',
});

export function siteTime(instant: string) {
  return display.format(new Date(instant));
}

function siteOffset(instant: number) {
  const parts = Object.fromEntries(wallClock.formatToParts(instant).map(({ type, value }) => [type, Number(value)]));
  const seconds = Math.floor(instant / 1000) * 1000;
  return Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second) - seconds;
}

// Reads a datetime-local value as site wall-clock time. The second pass uses the offset in force at
// the first estimate, which settles a time read across a change of the site offset.
export function siteTimeToUtc(local: string) {
  const asUtc = Date.parse(`${local}:00Z`);
  return new Date(asUtc - siteOffset(asUtc - siteOffset(asUtc))).toISOString();
}
