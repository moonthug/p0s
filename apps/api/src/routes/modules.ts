import { Hono } from 'hono';
import { describeRoute } from 'hono-openapi';
import { z } from 'zod';

import { ModuleInfo } from '@p0s/shared';

import type { AppEnv } from '../container';
import { jsonResponse } from './openapi';

/** GET /modules — what the print routes will convert, and the template each module prints with. */
export const moduleRoutes = new Hono<AppEnv>().get(
  '/',
  describeRoute({
    tags: ['Modules'],
    summary: 'Installed modules',
    description:
      'Modules convert input they recognise before it prints: text modules on `/print/text`, raw modules on ' +
      '`/print/raw`. A module with a template prints through it, so editing the template restyles its receipts.',
    responses: { 200: jsonResponse(z.array(ModuleInfo), 'Modules') },
  }),
  (c) => c.json(c.var.di.get('moduleRegistry').list()),
);
