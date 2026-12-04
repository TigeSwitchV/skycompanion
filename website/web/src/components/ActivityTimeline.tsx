import { useState } from 'react';
import { duration } from '../lib';
import { ACTIVITY_COLOR, ACTIVITY_LABEL, ACTIVITIES, CONFIDENCE_LABEL, layoutTimeline, type Activity, type Segment, type TimelineRow } from '../efficiency';
import { Swatch } from './ui';

function clock(t: number) {
	return new Date(t).toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', second: '2-digit' });
}

function secs(ms: number) {
	return ms < 60_000 ? `${Math.max(1, Math.round(ms / 1000))}s` : duration(ms);
}

/**
 * One strip with every activity interval of a session, pauses squeezed out. Confirmed time is solid,
 * estimated time is striped and unknown time is faded, so guesses never look like facts.
 */
export function ActivityTimeline({ rows }: { rows: TimelineRow[] }) {
	const { segments, breaks, totalMs } = layoutTimeline(rows);
	const [hover, setHover] = useState<Segment | null>(null);
	if (!segments.length) return <div className="py-6 text-center text-xs text-ink-3">No timeline was saved for this session</div>;
	const present = ACTIVITIES.filter((a) => segments.some((s) => s.activity === a));
	return (
		<div>
			<div className="relative h-10 w-full overflow-hidden rounded-md bg-panel-2" onMouseLeave={() => setHover(null)}>
				{segments.map((s, i) => {
					const color = ACTIVITY_COLOR[s.activity as Activity] ?? '#888';
					const style: React.CSSProperties = {
						left: `${s.left * 100}%`,
						width: `max(${s.width * 100}%, 1px)`,
						background:
							s.confidence === 'estimated'
								? `repeating-linear-gradient(135deg, ${color} 0 4px, color-mix(in srgb, ${color} 55%, transparent) 4px 7px)`
								: color,
						opacity: s.confidence === 'unknown' ? 0.45 : hover && hover !== s ? 0.75 : 1,
					};
					return <div key={i} className="absolute top-0 h-full" style={style} onMouseEnter={() => setHover(s)} aria-label={`${ACTIVITY_LABEL[s.activity as Activity]}, ${secs(s.durationMs)}`} />;
				})}
				{breaks.map((b, i) => (
					<div key={'b' + i} className="absolute top-0 h-full w-0.5 bg-ink" style={{ left: `${b * 100}%` }} title="Paused here" />
				))}
			</div>
			<div className="mt-1 flex justify-between text-[11px] text-ink-3">
				<span>{clock(segments[0].start)}</span>
				<span>{duration(totalMs)} tracked</span>
				<span>{clock(segments[segments.length - 1].end)}</span>
			</div>
			<div className="mt-2 min-h-[2.5rem] rounded-md border border-line bg-panel-2 px-3 py-2 text-xs">
				{hover ? (
					<div className="flex flex-wrap items-center gap-x-3 gap-y-1">
						<span className="flex items-center gap-1.5 font-medium text-ink">
							<Swatch color={ACTIVITY_COLOR[hover.activity as Activity]} />
							{ACTIVITY_LABEL[hover.activity as Activity] ?? hover.activity}
						</span>
						<span className="tabular text-ink-2">
							{clock(hover.start)} to {clock(hover.end)} · {secs(hover.durationMs)}
						</span>
						<span className="text-ink-3">{CONFIDENCE_LABEL[hover.confidence] ?? hover.confidence}</span>
						{hover.label && <span className="text-ink-3">· {hover.label}</span>}
					</div>
				) : (
					<span className="text-ink-3">Hover the strip to see each stretch.</span>
				)}
			</div>
			<div className="mt-3 flex flex-wrap gap-x-4 gap-y-1.5 text-[11px] text-ink-3">
				{present.map((a) => (
					<span key={a} className="flex items-center gap-1.5">
						<Swatch color={ACTIVITY_COLOR[a]} />
						{ACTIVITY_LABEL[a]}
					</span>
				))}
				<span className="flex items-center gap-1.5">
					<span className="inline-block size-2.5 rounded-sm" style={{ background: 'repeating-linear-gradient(135deg, #888 0 2px, transparent 2px 4px)' }} />
					striped = estimated
				</span>
				<span className="flex items-center gap-1.5">
					<span className="inline-block size-2.5 rounded-sm bg-[#888] opacity-45" />
					faded = unknown
				</span>
				{breaks.length > 0 && (
					<span className="flex items-center gap-1.5">
						<span className="inline-block h-2.5 w-0.5 bg-ink" />
						pause (left out)
					</span>
				)}
			</div>
		</div>
	);
}
