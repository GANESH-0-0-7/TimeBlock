export function timeAgo(iso?: string): string {
  if (!iso) return "";
  const seconds = (new Date(iso).getTime() - Date.now()) / 1000;
  const units: [Intl.RelativeTimeFormatUnit, number][] = [["year", 31536000], ["month", 2592000], ["day", 86400], ["hour", 3600], ["minute", 60]];
  const rtf = new Intl.RelativeTimeFormat("en", { numeric: "auto" });
  for (const [unit, size] of units) if (Math.abs(seconds) >= size) return rtf.format(Math.round(seconds / size), unit);
  return "just now";
}

export const bytes = (n: number) => (n < 1024 ? `${n} B` : n < 1048576 ? `${(n / 1024).toFixed(1)} KB` : `${(n / 1048576).toFixed(1)} MB`);

/** Shade level 0-4 for the contribution calendar. */
export const level = (count: number) => (count === 0 ? 0 : count < 3 ? 1 : count < 6 ? 2 : count < 10 ? 3 : 4);

export function calendarDays(year: number): (string | null)[] {
  const first = new Date(Date.UTC(year, 0, 1));
  const days: (string | null)[] = Array(first.getUTCDay()).fill(null);
  for (let d = first; d.getUTCFullYear() === year; d = new Date(d.getTime() + 86400000)) days.push(d.toISOString().slice(0, 10));
  return days;
}
