export function LineChart({
  points,
  label,
}: {
  points: { x: string; y: number }[];
  label: string;
}) {
  if (points.length === 0) {
    return <p className="text-mute">Brak danych. Pojawią się po zapisie treningu, rekordu albo masy ciała.</p>;
  }
  const values = points.map((point) => point.y);
  const min = Math.min(...values);
  const max = Math.max(...values);
  const width = 640;
  const height = 220;
  const pad = 20;
  const coords = points.map((point, index) => {
    const x =
      points.length === 1
        ? width / 2
        : pad + (index / (points.length - 1)) * (width - pad * 2);
    const y = max === min ? height / 2 : pad + (1 - (point.y - min) / (max - min)) * (height - pad * 2);
    return `${x},${y}`;
  });
  return (
    <figure>
      <figcaption className="mb-2 text-mute">{label}</figcaption>
      <svg viewBox={`0 0 ${width} ${height}`} className="w-full" role="img" aria-label={label}>
        <polyline fill="none" stroke="#d4f542" strokeWidth="3" points={coords.join(" ")} />
      </svg>
    </figure>
  );
}
