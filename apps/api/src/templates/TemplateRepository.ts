import { and, asc, eq, isNull } from 'drizzle-orm';

import type { Template, TemplateVars } from '@p0s/shared';

import type { Database } from '../db/Database';
import { type TemplateRow, templates } from '../db/schema';

export type TemplateWrite = { title: string; body: string; sample: TemplateVars };

const toTemplate = (row: TemplateRow): Template => ({ ...row });

/** Templates stored in SQLite, keyed by their URL-safe name. */
export class TemplateRepository {
  constructor(private readonly db: Database) {}

  list(): Template[] {
    return this.orm.select().from(templates).orderBy(asc(templates.title)).all().map(toTemplate);
  }

  get(name: string): Template | null {
    const row = this.orm.select().from(templates).where(eq(templates.name, name)).get();

    return row ? toTemplate(row) : null;
  }

  /** Returns null if a template with that name already exists. */
  create(name: string, input: TemplateWrite): Template | null {
    const now = Date.now();
    const row = this.orm
      .insert(templates)
      .values({ name, ...input, createdAt: now, updatedAt: now })
      .onConflictDoNothing()
      .returning()
      .get();

    return row ? toTemplate(row) : null;
  }

  /**
   * Adds a module's template the first time, and keeps it marked as the module's afterwards. Edits are kept:
   * the stored body is only written when the template doesn't exist yet.
   */
  install(name: string, module: string, input: TemplateWrite): Template {
    const now = Date.now();

    const row = this.orm
      .insert(templates)
      .values({ name, ...input, module, createdAt: now, updatedAt: now })
      .onConflictDoUpdate({ target: templates.name, set: { module } })
      .returning()
      .get();

    return toTemplate(row);
  }

  update(name: string, input: TemplateWrite): Template | null {
    const row = this.orm
      .update(templates)
      .set({ ...input, updatedAt: Date.now() })
      .where(eq(templates.name, name))
      .returning()
      .get();

    return row ? toTemplate(row) : null;
  }

  /** Module templates are never deleted: the module would only install them again. */
  delete(name: string): boolean {
    return (
      this.orm
        .delete(templates)
        .where(and(eq(templates.name, name), isNull(templates.module)))
        .run().changes > 0
    );
  }

  private get orm() {
    return this.db.orm;
  }
}
