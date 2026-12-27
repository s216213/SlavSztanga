export function LineChart({
  points,
  label,
  unit = "kg",
  emptyText = "Brak danych. Pojawią się po zapisie treningu, rekordu albo masy ciała.",
  targetValue = null,
  targetLabel,
}: {
  points: { x: string; y: number }[];
  label: string;
  unit?: string;
  emptyText?: string;
  targetValue?: number | null;
  targetLabel?: string;
}) {
  if (points.length === 0) {
    return (
      <figure>
        <figcaption className="mb-3 font-bold">{label}</figcaption>
        <p className="rounded-[24px] border border-line bg-ink px-5 py-8 text-center text-sm leading-relaxed text-mute">{emptyText}</p>
      </figure>
    );
  }
  const values = points.map((point) => point.y);
  const rawMin = Math.min(...values, targetValue ?? Number.POSITIVE_INFINITY);
  const rawMax = Math.max(...values, targetValue ?? Number.NEGATIVE_INFINITY);
  const span = rawMax - rawMin || Math.max(1, rawMax * 0.1);
  const min = rawMin - span * 0.15;
  const max = rawMax + span * 0.15;
  const width = 640;
  const height = 176;
  const padX = 44;
  const padY = 24;
  const coords = points.map((point, index) => {
    const x =
      points.length === 1
        ? width / 2
        : padX + (index / (points.length - 1)) * (width - padX * 2);
    const y = padY + (1 - (point.y - min) / (max - min)) * (height - padY * 2);
    return { x, y, point };
  });
  const line = coords.map((c) => `${c.x},${c.y}`).join(" ");
  const area = `${padX},${height - padY} ${line} ${width - padX},${height - padY}`;
  const fmt = (value: number) => (Number.isInteger(value) ? `${value}` : value.toFixed(1).replace(".", ","));
  return (
    <figure>
      <figcaption className="mb-3 flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <span className="font-bold">{label}</span>
        <span className="text-sm text-mute tabular-nums">
          ostatnio {fmt(points[points.length - 1].y)}{unit ? ` ${unit}` : ""}
        </span>
      </figcaption>
      <svg viewBox={`0 0 ${width} ${height}`} className="w-full" role="img" aria-label={label}>
        {[0, 0.5, 1].map((ratio) => {
          const y = padY + ratio * (height - padY * 2);
          const value = max - ratio * (max - min);
          return (
            <g key={ratio}>
              <line x1={padX} x2={width - padX} y1={y} y2={y} stroke="var(--line)" strokeWidth="1" />
              <text x={padX - 6} y={y + 4} textAnchor="end" fontSize="11" fill="var(--faint)">
                {fmt(value)}
              </text>
            </g>
          );
        })}
        {targetValue != null ? (
          <g>
            <line
              x1={padX}
              x2={width - padX}
              y1={padY + (1 - (targetValue - min) / (max - min)) * (height - padY * 2)}
              y2={padY + (1 - (targetValue - min) / (max - min)) * (height - padY * 2)}
              stroke="var(--mute)"
              strokeWidth="1.5"
              strokeDasharray="6 5"
            />
            <text
              x={width - padX}
              y={padY + (1 - (targetValue - min) / (max - min)) * (height - padY * 2) - 5}
              textAnchor="end"
              fontSize="11"
              fill="var(--faint)"
            >
              {targetLabel ?? `Cel ${fmt(targetValue)}${unit ? ` ${unit}` : ""}`}
            </text>
          </g>
        ) : null}
        <polygon fill="var(--accent-container)" opacity="0.55" points={area} />
        <polyline fill="none" stroke="var(--accent-text)" strokeWidth="3" strokeLinejoin="round" strokeLinecap="round" points={line} />
        {coords.map((c, index) => (
          <circle key={index} cx={c.x} cy={c.y} r="4" fill="var(--card)" stroke="var(--accent-text)" strokeWidth="2">
            <title>
              {c.point.x}: {fmt(c.point.y)}{unit ? ` ${unit}` : ""}
            </title>
          </circle>
        ))}
        <text x={padX} y={height - 4} fontSize="11" fill="var(--faint)">
          {points[0].x}
        </text>
        <text x={width - padX} y={height - 4} textAnchor="end" fontSize="11" fill="var(--faint)">
          {points[points.length - 1].x}
        </text>
      </svg>
    </figure>
  );
}
