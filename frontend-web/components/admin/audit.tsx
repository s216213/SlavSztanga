"use client";

import { useEffect, useState } from "react";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import { auditLabel, entityLabel } from "./shared";
import type { AuditEntry } from "./shared";

export function AuditScreen() {
  const [rows, setRows] = useState<AuditEntry[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [action, setAction] = useState("");
  const [entity, setEntity] = useState("");
  const [more, setMore] = useState(true);
  useEffect(() => {
    api<{ entries: AuditEntry[] }>("/admin/audit?limit=100")
      .then((data) => {
        setRows(data.entries);
        setMore(data.entries.length >= 100);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);
  async function loadMore() {
    try {
      const data = await api<{ entries: AuditEntry[] }>(`/admin/audit?limit=100&offset=${rows?.length ?? 0}`);
      setRows((current) => [...(current ?? []), ...data.entries]);
      setMore(data.entries.length >= 100);
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }
  if (error) return <Banner kind="error">{error}</Banner>;
  if (!rows) return <Pending />;
  const visible = rows.filter((row) => (action ? row.action === action : true) && (entity ? row.entity === entity : true));
  const actions = [...new Set(rows.map((row) => row.action))];
  const entities = [...new Set(rows.map((row) => row.entity))];
  return (
    <div>
      <PageTitle title={t.audit} />
      <div className="mb-4 grid gap-3 sm:grid-cols-2">
        <Field label="Zdarzenie">
          <select className={fieldClass} value={action} onChange={(e) => setAction(e.target.value)}>
            <option value="">Wszystkie</option>
            {actions.map((item) => (
              <option key={item} value={item}>{auditLabel(item)}</option>
            ))}
          </select>
        </Field>
        <Field label="Obiekt">
          <select className={fieldClass} value={entity} onChange={(e) => setEntity(e.target.value)}>
            <option value="">Wszystkie</option>
            {entities.map((item) => (
              <option key={item} value={item}>{entityLabel(item)}</option>
            ))}
          </select>
        </Field>
      </div>
      {visible.length === 0 ? (
        <Empty
          title={t.noResults}
          text="Żadne zdarzenie nie pasuje do wybranych filtrów."
          action="Wyczyść filtry"
          onAction={() => {
            setAction("");
            setEntity("");
          }}
        />
      ) : null}
      <div className="grid gap-2 lg:grid-cols-2">
        {visible.map((row) => (
          <Card key={row.id} className="p-4 sm:p-4">
            <p className="text-sm font-semibold text-paper">
              {auditLabel(row.action)} · {entityLabel(row.entity)}
            </p>
            <p className="mt-1 text-sm text-mute">
              {new Date(row.created_at).toLocaleString("pl-PL", { timeZone: "Europe/Warsaw" })} · {row.actor_login ?? "system"}
            </p>
          </Card>
        ))}
      </div>
      {more ? (
        <Button className="mt-4" tone="line" onClick={() => void loadMore()}>
          Pokaż starsze
        </Button>
      ) : null}
    </div>
  );
}
