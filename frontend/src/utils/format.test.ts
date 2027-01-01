import { describe, expect, it } from "vitest";
import { bytes, calendarDays, level, timeAgo } from "./format";

describe("format", () => {
  it("formats sizes", () => { expect(bytes(12)).toBe("12 B"); expect(bytes(2048)).toBe("2.0 KB"); expect(bytes(3 * 1048576)).toBe("3.0 MB"); });
  it("buckets contribution levels", () => { expect([0, 1, 3, 6, 10].map(level)).toEqual([0, 1, 2, 3, 4]); });
  it("builds a calendar padded to the first weekday", () => {
    const days = calendarDays(2028);
    expect(days.filter(Boolean)).toHaveLength(366);
    expect(days.indexOf("2028-01-01")).toBe(6);
  });
  it("describes recent times", () => { expect(timeAgo(new Date().toISOString())).toBe("just now"); });
});
