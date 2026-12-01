import { Hono } from 'hono';
import { bodyLimit } from 'hono/body-limit';
import { describeRoute } from 'hono-openapi';

import { Job } from '@p0s/shared';

import type { AppEnv } from '../container';
import type { Conversion } from '../modules/ModuleRegistry';
import type { EnqueueInput } from '../PrintQueue';
import { ReceiptRenderer } from '../ReceiptRenderer';
import { errorResponse, jsonResponse, validate } from './openapi';
import { DocBody, ImageForm, MAX_UPLOAD_BYTES, RawQuery, TextBody } from './schemas';

/** A module's output, recorded as a template job when it came from the module's template. */
const conversionJob = (conversion: Conversion, payload: Uint8Array): EnqueueInput => ({
  kind: conversion.template ? 'template' : 'receiptline',
  source: conversion.doc,
  template: conversion.template,
  vars: conversion.vars,
  payload,
});

/** POST /print/* — render, persist and enqueue. Always 202 { job }. */
export const printRoutes = new Hono<AppEnv>()
  .post(
    '/',
    describeRoute({
      tags: ['Print'],
      summary: 'Print a ReceiptLine document',
      responses: { 202: jsonResponse(Job, 'Queued') },
    }),
    validate('json', DocBody),
    async (c) => {
      const { doc } = c.req.valid('json');
      const payload = c.var.di.get('renderer').toEscPos(doc);
      const job = await c.var.di.get('printQueue').enqueue({ kind: 'receiptline', source: doc, payload });

      return c.json(job, 202);
    },
  )

  .post(
    '/text',
    describeRoute({
      tags: ['Print'],
      summary: 'Print plain text exactly as written',
      description:
        'Text a module recognises (e.g. BeerXML) is converted first, unless `modules` is false. See `GET /modules`.',
      responses: { 202: jsonResponse(Job, 'Queued') },
    }),
    validate('json', TextBody),
    async (c) => {
      const { text, modules } = c.req.valid('json');
      const renderer = c.var.di.get('renderer');
      const queue = c.var.di.get('printQueue');
      const conversion = modules ? c.var.di.get('moduleRegistry').convertText(text) : null;

      if (conversion) {
        return c.json(await queue.enqueue(conversionJob(conversion, renderer.toEscPos(conversion.doc))), 202);
      }

      const payload = renderer.toEscPos(ReceiptRenderer.textDocument(text));
      const job = await queue.enqueue({ kind: 'text', source: text, payload });

      return c.json(job, 202);
    },
  )

  .post(
    '/image',
    describeRoute({
      tags: ['Print'],
      summary: 'Print an image',
      description: 'Multipart upload. Images longer than about 25 cm are rejected unless `force` is true.',
      responses: { 202: jsonResponse(Job, 'Queued'), 422: errorResponse('Too long to print without force') },
    }),
    bodyLimit({ maxSize: MAX_UPLOAD_BYTES }),
    validate('form', ImageForm),
    async (c) => {
      const { image, mode, width, rotate, force } = c.req.valid('form');
      const input = Buffer.from(await image.arrayBuffer());

      const processed = await c.var.di
        .get('imageProcessor')
        .process(input, { mode, widthPercent: width, rotate, force });

      const doc = ReceiptRenderer.imageDocument(processed.png);
      const payload = c.var.di.get('renderer').toEscPos(doc, { gradient: processed.mode === 'photo' });
      const job = await c.var.di.get('printQueue').enqueue({ kind: 'image', image: processed.png, payload });

      return c.json(job, 202);
    },
  )

  .post(
    '/raw',
    describeRoute({
      tags: ['Print'],
      summary: 'Send raw ESC/POS bytes',
      description:
        'Body is sent to the printer unchanged (application/octet-stream), unless a raw module recognises it and ' +
        '`modules` is true.',
      requestBody: { content: { 'application/octet-stream': { schema: { type: 'string', format: 'binary' } } } },
      responses: { 202: jsonResponse(Job, 'Queued'), 400: errorResponse('Empty body') },
    }),
    validate('query', RawQuery),
    async (c) => {
      const payload = new Uint8Array(await c.req.arrayBuffer());

      if (payload.length === 0) {
        return c.json({ error: 'empty body' }, 400);
      }

      const queue = c.var.di.get('printQueue');
      const conversion = c.req.valid('query').modules ? c.var.di.get('moduleRegistry').convertRaw(payload) : null;

      if (conversion) {
        const rendered = c.var.di.get('renderer').toEscPos(conversion.doc);

        return c.json(await queue.enqueue(conversionJob(conversion, rendered)), 202);
      }

      return c.json(await queue.enqueue({ kind: 'raw', payload }), 202);
    },
  );
