import { get } from "../api/client";
import { useLoad } from "../hooks/useLoad";
import type { Contributions } from "../types";
import { calendarDays, level, timeAgo } from "../utils/format";
import { Empty, Loaded, Section } from "./ui";

const SHADES = ["bg-line opacity-50", "bg-solid/30", "bg-solid/50", "bg-solid/75", "bg-solid"];

export function Calendar({ data }: { data: Contributions }) {
  return <div className="p-4">
    <p className="mb-3 text-muted">{data.total} contributions in {data.year}</p>
    <div className="grid grid-flow-col grid-rows-7 justify-start gap-[3px] overflow-x-auto pb-1">
      {calendarDays(data.year).map((day, i) => day
        ? <span key={day} title={`${data.days[day] ?? 0} on ${day}`} className={`size-[10px] rounded-[2px] ${SHADES[level(data.days[day] ?? 0)]}`} />
        : <span key={i} className="size-[10px]" />)}
    </div>
    <dl className="mt-4 flex flex-wrap gap-6">
      {Object.entries(data.totals).map(([type, n]) => <div key={type}><dd className="text-xl font-semibold">{n}</dd><dt className="text-xs text-muted">{type.toLowerCase().replace("_", " ")}</dt></div>)}
    </dl>
  </div>;
}

export function ContributionPanel({ username }: { username: string }) {
  const state = useLoad(() => get<Contributions>(`/analytics/users/${username}/contributions`), [username]);
  return <Loaded state={state}>{(data) => <div className="space-y-6">
    <Section title="Contribution graph"><Calendar data={data} /></Section>
    <Section title="Recent activity">
      {data.recent.length === 0 ? <Empty title="No activity yet">Push a commit or open an issue.</Empty> : data.recent.slice(0, 10).map((a, i) =>
        <div key={i} className="row justify-between">
          <div className="min-w-0"><p className="truncate">{a.summary}</p><p className="text-xs text-muted">{a.type.toLowerCase().replace("_", " ")} · {a.repositoryName}</p></div>
          <time className="shrink-0 text-xs text-muted">{timeAgo(a.occurredAt)}</time>
        </div>)}
    </Section>
  </div>}</Loaded>;
}
