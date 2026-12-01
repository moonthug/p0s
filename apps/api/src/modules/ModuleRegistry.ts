import type { ModuleInfo, TemplateVars } from '@p0s/shared';

import type { TemplateRenderer } from '../templates/TemplateRenderer';
import type { TemplateRepository } from '../templates/TemplateRepository';
import type { ModuleReceipt, PrintModule, RawModule, TextModule } from './types';

/** What a module turned the input into, ready to render and record as a job. */
export type Conversion = {
  module: string;
  doc: string;
  /** Set when the receipt came from the module's template, so the job records it */
  template: string | null;
  /** The template's variables, when there was exactly one receipt */
  vars: TemplateVars | null;
};

/** A ReceiptLine line of just `=` cuts the paper. */
const CUT = '\n=\n';

/** The installed modules. Print routes offer their input to each in turn, and the first that matches converts it. */
export class ModuleRegistry {
  constructor(
    private readonly modules: PrintModule[],
    private readonly templates: TemplateRepository,
    private readonly renderer: TemplateRenderer,
  ) {}

  /** Installs each module's template, checking it renders with its own sample first. */
  start() {
    for (const module of this.modules) {
      if (module.template) {
        this.renderer.render(module.template.body, module.template.sample);
        this.templates.install(module.name, module.name, module.template);
      }
    }
  }

  list(): ModuleInfo[] {
    return this.modules.map(({ name, title, description, input, template }) => ({
      name,
      title,
      description,
      input,
      template: template ? name : null,
    }));
  }

  convertText(text: string): Conversion | null {
    for (const module of this.modules.filter((m): m is TextModule => m.input === 'text')) {
      const receipts = module.match(text);

      if (receipts?.length) {
        return this.render(module, receipts);
      }
    }

    return null;
  }

  convertRaw(bytes: Uint8Array): Conversion | null {
    for (const module of this.modules.filter((m): m is RawModule => m.input === 'raw')) {
      const receipts = module.match(bytes);

      if (receipts?.length) {
        return this.render(module, receipts);
      }
    }

    return null;
  }

  /** Renders with the stored template, so the user's edits to it apply. */
  private render(module: PrintModule, receipts: ModuleReceipt[]): Conversion {
    const template = module.template ? this.templates.get(module.name) : null;

    const docs = receipts.map((receipt) => {
      if ('doc' in receipt) {
        return receipt.doc;
      }

      if (!template) {
        throw new Error(`Module "${module.name}" returned variables but has no template`);
      }

      return this.renderer.render(template.body, receipt.vars);
    });

    const only = receipts.length === 1 ? receipts[0] : null;

    return {
      module: module.name,
      doc: docs.join(CUT),
      template: template?.name ?? null,
      vars: only && 'vars' in only ? only.vars : null,
    };
  }
}
