import type { TemplateVars } from '@p0s/shared';

import type { TemplateWrite } from '../templates/TemplateRepository';

/**
 * One receipt a module made: variables for its template, or (for a module without one) a ReceiptLine document.
 */
export type ModuleReceipt = { vars: TemplateVars } | { doc: string };

type ModuleBase = {
  /** URL-safe, also the name of the module's template */
  readonly name: string;
  readonly title: string;
  readonly description: string;
  /** Installed on startup. The user can edit it to restyle the module's receipts, but not delete it. */
  readonly template?: TemplateWrite;
};

/** Runs on /print/text and /preview/text. */
export type TextModule = ModuleBase & {
  readonly input: 'text';
  /** null when the text isn't something this module handles; one receipt per item otherwise. */
  match(text: string): ModuleReceipt[] | null;
};

/** Runs on /print/raw. */
export type RawModule = ModuleBase & {
  readonly input: 'raw';
  /** null when the bytes aren't something this module handles; one receipt per item otherwise. */
  match(bytes: Uint8Array): ModuleReceipt[] | null;
};

export type PrintModule = TextModule | RawModule;
