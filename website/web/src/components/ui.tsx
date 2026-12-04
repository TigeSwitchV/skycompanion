import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { api } from '../lib';

/** Loads JSON from the API; reloads when `path` or `refreshKey` changes. Keeps the old data while reloading. */
export function useApi<T>(path: string | null, refreshKey: unknown = 0) {
	const [data, setData] = useState<T | null>(null);
	const [error, setError] = useState<string | null>(null);
	const [loading, setLoading] = useState(false);
	const seq = useRef(0);
	const load = useCallback(() => {
		if (!path) return;
		const n = ++seq.current;
		setLoading(true);
		api<T>(path)
			.then((d) => {
				if (n === seq.current) {
					setData(d);
					setError(null);
				}
			})
			.catch((e) => n === seq.current && setError((e as Error).message))
			.finally(() => n === seq.current && setLoading(false));
	}, [path]);
	useEffect(load, [load, refreshKey]);
	return { data, error, loading, reload: load };
}

export function Card({ title, subtitle, action, children, className = '' }: { title?: ReactNode; subtitle?: ReactNode; action?: ReactNode; children: ReactNode; className?: string }) {
	return (
		<section className={`rounded-xl border border-line bg-panel p-4 sm:p-5 ${className}`}>
			{(title || action) && (
				<header className="mb-4 flex flex-wrap items-start justify-between gap-2">
					<div>
						{title && <h2 className="text-sm font-semibold text-ink">{title}</h2>}
						{subtitle && <p className="mt-0.5 text-xs text-ink-3">{subtitle}</p>}
					</div>
					{action}
				</header>
			)}
			{children}
		</section>
	);
}

export function Stat({ label, value, sub, tone }: { label: string; value: ReactNode; sub?: ReactNode; tone?: 'good' | 'warn' | 'muted' }) {
	return (
		<div className="rounded-xl border border-line bg-panel px-4 py-3.5">
			<div className="text-xs font-medium tracking-wide text-ink-3 uppercase">{label}</div>
			<div className={`tabular mt-1 text-2xl font-semibold ${tone === 'muted' ? 'text-ink-3' : 'text-ink'}`}>{value}</div>
			{sub && <div className={`mt-0.5 text-xs ${tone === 'warn' ? 'text-warn' : 'text-ink-3'}`}>{sub}</div>}
		</div>
	);
}

export function Grid({ children, cols = 4 }: { children: ReactNode; cols?: 2 | 3 | 4 | 5 }) {
	const c = { 2: 'lg:grid-cols-2', 3: 'lg:grid-cols-3', 4: 'lg:grid-cols-4', 5: 'lg:grid-cols-5' }[cols];
	return <div className={`grid grid-cols-1 gap-3 sm:grid-cols-2 ${c}`}>{children}</div>;
}

export function Loading() {
	return (
		<div className="flex items-center gap-2 py-16 text-sm text-ink-3">
			<span className="size-2 animate-pulse rounded-full bg-accent" /> Loading…
		</div>
	);
}

export function ErrorBox({ message, onRetry }: { message: string; onRetry?: () => void }) {
	return (
		<div className="rounded-xl border border-bad/40 bg-bad/10 p-4 text-sm text-ink">
			<div className="font-semibold">Something went wrong</div>
			<div className="mt-1 text-ink-2">{message}</div>
			{onRetry && (
				<button onClick={onRetry} className="mt-3 rounded-md border border-line px-3 py-1 text-xs hover:bg-panel-2">
					Try again
				</button>
			)}
		</div>
	);
}

export function Empty({ title, children }: { title: string; children?: ReactNode }) {
	return (
		<div className="rounded-xl border border-dashed border-line px-6 py-14 text-center">
			<div className="text-sm font-semibold text-ink-2">{title}</div>
			{children && <div className="mx-auto mt-2 max-w-md text-xs text-ink-3">{children}</div>}
		</div>
	);
}

export function Note({ children, tone = 'info' }: { children: ReactNode; tone?: 'info' | 'warn' }) {
	return (
		<div className={`flex gap-2 rounded-lg border px-3 py-2 text-xs ${tone === 'warn' ? 'border-warn/40 bg-warn/10 text-ink-2' : 'border-line bg-panel-2 text-ink-3'}`}>
			<span aria-hidden>{tone === 'warn' ? '⚠' : 'ⓘ'}</span>
			<div>{children}</div>
		</div>
	);
}

export function Badge({ children, tone = 'muted' }: { children: ReactNode; tone?: 'muted' | 'good' | 'warn' | 'bad' | 'accent' }) {
	const c = {
		muted: 'bg-panel-2 text-ink-3 border-line',
		good: 'bg-good/15 text-good border-good/30',
		warn: 'bg-warn/15 text-warn border-warn/30',
		bad: 'bg-bad/15 text-bad border-bad/30',
		accent: 'bg-accent/15 text-accent border-accent/30',
	}[tone];
	return <span className={`inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium whitespace-nowrap ${c}`}>{children}</span>;
}

export function StatusBadge({ status }: { status: string }) {
	if (status === 'completed') return <Badge tone="good">✓ Completed</Badge>;
	if (status === 'in_progress') return <Badge tone="accent">● In progress</Badge>;
	return <Badge tone="warn">! Interrupted</Badge>;
}

export function Segmented<T extends string>({ value, options, onChange, size = 'sm' }: { value: T; options: { value: T; label: string }[]; onChange: (v: T) => void; size?: 'sm' | 'xs' }) {
	return (
		<div className="inline-flex rounded-lg border border-line bg-panel-2 p-0.5" role="tablist">
			{options.map((o) => (
				<button
					key={o.value}
					role="tab"
					aria-selected={o.value === value}
					onClick={() => onChange(o.value)}
					className={`rounded-md ${size === 'xs' ? 'px-2 py-0.5 text-[11px]' : 'px-2.5 py-1 text-xs'} font-medium transition-colors ${o.value === value ? 'bg-accent text-white' : 'text-ink-2 hover:text-ink'}`}
				>
					{o.label}
				</button>
			))}
		</div>
	);
}

export function Select({ value, onChange, children, label }: { value: string; onChange: (v: string) => void; children: ReactNode; label?: string }) {
	return (
		<label className="inline-flex items-center gap-2 text-xs text-ink-3">
			{label}
			<select value={value} onChange={(e) => onChange(e.target.value)} className="rounded-lg border border-line bg-panel-2 px-2 py-1.5 text-xs text-ink outline-none focus:border-accent">
				{children}
			</select>
		</label>
	);
}

export function Button({ children, onClick, tone = 'default', disabled, type = 'button' }: { children: ReactNode; onClick?: () => void; tone?: 'default' | 'primary' | 'danger'; disabled?: boolean; type?: 'button' | 'submit' }) {
	const c = {
		default: 'border-line bg-panel-2 text-ink hover:border-ink-3',
		primary: 'border-accent bg-accent text-white hover:brightness-110',
		danger: 'border-bad/50 bg-bad/10 text-bad hover:bg-bad/20',
	}[tone];
	return (
		<button type={type} disabled={disabled} onClick={onClick} className={`rounded-lg border px-3 py-1.5 text-xs font-medium transition disabled:opacity-40 ${c}`}>
			{children}
		</button>
	);
}

export function Table({ head, children, className = '' }: { head: ReactNode[]; children: ReactNode; className?: string }) {
	return (
		<div className={`-mx-4 overflow-x-auto sm:mx-0 ${className}`}>
			<table className="tabular w-full min-w-[560px] text-left text-sm">
				<thead>
					<tr className="border-b border-line text-xs text-ink-3">
						{head.map((h, i) => (
							<th key={i} className={`px-3 py-2 font-medium ${i > 0 ? 'text-right' : ''}`}>
								{h}
							</th>
						))}
					</tr>
				</thead>
				<tbody className="divide-y divide-line/60">{children}</tbody>
			</table>
		</div>
	);
}

export function Td({ children, right = true, className = '' }: { children: ReactNode; right?: boolean; className?: string }) {
	return <td className={`whitespace-nowrap px-3 py-2 ${right ? 'text-right' : ''} ${className}`}>{children}</td>;
}

export function Swatch({ color }: { color: string }) {
	return <span className="inline-block size-2.5 shrink-0 rounded-sm" style={{ background: color }} />;
}

export function Progress({ value }: { value: number }) {
	return (
		<div className="h-2 w-full overflow-hidden rounded-full bg-panel-2">
			<div className="h-full rounded-full bg-accent transition-all" style={{ width: `${Math.max(0, Math.min(1, value)) * 100}%` }} />
		</div>
	);
}
