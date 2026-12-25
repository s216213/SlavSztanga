"use client";

import type { Dispatch, FormEvent, SetStateAction } from "react";
import { Modal } from "@/components/modal";
import { Button, Field, Icon, fieldClass } from "@/components/ui";
import type { Tag } from "@/lib/types";

export function TagModals({
  tagModal,
  setTagModal,
  addTag,
  tagError,
  tagName,
  setTagName,
  editingTag,
  setEditingTag,
  submitTagEdit,
  editingTagError,
  editingTagName,
  setEditingTagName,
  busyId,
}: {
  tagModal: boolean;
  setTagModal: Dispatch<SetStateAction<boolean>>;
  addTag: (event: FormEvent) => Promise<void>;
  tagError: string | null;
  tagName: string;
  setTagName: Dispatch<SetStateAction<string>>;
  editingTag: Tag | null;
  setEditingTag: Dispatch<SetStateAction<Tag | null>>;
  submitTagEdit: (event: FormEvent) => Promise<void>;
  editingTagError: string | null;
  editingTagName: string;
  setEditingTagName: Dispatch<SetStateAction<string>>;
  busyId: string | null;
}) {
  return (
    <>
    <Modal
      open={tagModal}
      onClose={() => setTagModal(false)}
      icon="plus"
      title="Nowy tag"
      hint="Tag partii mięśniowej, np. plecy, nogi, obręcz barkowa. Zarchiwizowane tagi przywrócisz w widoku „Zarchiwizowane”."
    >
      <form onSubmit={addTag} className="grid gap-4" noValidate>
        <Field label="Nazwa tagu *" error={tagError}>
          <input
            className={`${fieldClass} rounded-2xl px-3.5`}
            value={tagName}
            maxLength={40}
            onChange={(e) => setTagName(e.target.value)}
            placeholder="Np. plecy"
            aria-invalid={Boolean(tagError)}
          />
        </Field>
        <Button type="submit">
          <Icon name="plus" />
          Dodaj tag
        </Button>
      </form>
    </Modal>

    <Modal
      open={editingTag != null}
      onClose={() => setEditingTag(null)}
      icon="edit"
      title={editingTag ? `Edytuj tag „${editingTag.name}”` : "Edytuj tag"}
      hint="Nowa nazwa pojawi się przy wszystkich ćwiczeniach z tym tagiem."
    >
      {editingTag ? (
        <form onSubmit={submitTagEdit} className="grid gap-4" noValidate>
          <Field label="Nowa nazwa tagu *" error={editingTagError}>
            <input
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={editingTagName}
              maxLength={40}
              onChange={(e) => setEditingTagName(e.target.value)}
              aria-invalid={Boolean(editingTagError)}
            />
          </Field>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={busyId === editingTag.id}>
              <Icon name="check" />
              Zapisz nazwę
            </Button>
            <Button tone="line" onClick={() => setEditingTag(null)}>
              Anuluj
            </Button>
          </div>
        </form>
      ) : null}
    </Modal>
    </>
  );
}
