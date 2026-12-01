import { XMLParser, XMLValidator } from 'fast-xml-parser';

import type { TemplateVars } from '@p0s/shared';

import type { TemplateWrite } from '../../templates/TemplateRepository';
import type { ModuleReceipt, TextModule } from '../types';
import { BEERXML_TEMPLATE } from './beerXmlTemplate';
import { SAMPLE_RECIPE } from './sampleRecipe';

type XmlNode = Record<string, unknown>;

/** Elements that may repeat. Listing them means one item still parses as an array. */
const REPEATED = new Set(['RECIPE', 'HOP', 'FERMENTABLE', 'MISC', 'YEAST', 'MASH_STEP']);

/** Cheap check before parsing, so ordinary text never reaches the XML parser. */
const LOOKS_LIKE_BEERXML = /<recipe[\s>]/i;

const MINUTES_PER_DAY = 24 * 60;

/** Rounds to at most `places` decimals and drops trailing zeros: 4.50 → "4.5". */
const round = (n: number, places: number) => String(Number(n.toFixed(places)));

const weight = (kg: number) => (kg >= 1 ? `${round(kg, 2)} kg` : `${round(kg * 1000, 0)} g`);

const volume = (litres: number) => (litres >= 1 ? `${round(litres, 1)} L` : `${round(litres * 1000, 0)} ml`);

/**
 * Turns BeerXML 1.0 (the recipe format BeerSmith, Brewfather and others export) into a recipe card.
 * Units in BeerXML are fixed: kilograms, litres, minutes, °C, and SRM for colour.
 */
export class BeerXmlModule implements TextModule {
  readonly name = 'beerxml';
  readonly title = 'BeerXML recipe';
  readonly description = 'Prints a BeerXML brewing recipe as a recipe card.';
  readonly input = 'text';

  private readonly parser = new XMLParser({
    ignoreAttributes: true,
    parseTagValue: false,
    trimValues: true,
    // Exporters write character references (`&#32;`, `&#176;`), which are only decoded with this on.
    htmlEntities: true,
    // The spec's tags are upper case, but not every exporter follows it.
    transformTagName: (tag) => tag.toUpperCase(),
    isArray: (tag) => REPEATED.has(tag),
  });

  readonly template: TemplateWrite = {
    title: 'BeerXML recipe',
    body: BEERXML_TEMPLATE,
    sample: this.recipes(SAMPLE_RECIPE)?.[0] ?? {},
  };

  match(text: string): ModuleReceipt[] | null {
    return this.recipes(text)?.map((vars) => ({ vars })) ?? null;
  }

  /** Each recipe's template variables, or null if the text isn't BeerXML. */
  private recipes(text: string): TemplateVars[] | null {
    if (!LOOKS_LIKE_BEERXML.test(text) || XMLValidator.validate(text) !== true) {
      return null;
    }

    const root = this.parser.parse(text) as XmlNode;
    const recipes = (node(root.RECIPES).RECIPE ?? root.RECIPE) as XmlNode[] | undefined;

    return recipes?.length ? recipes.map((recipe) => this.recipe(recipe)) : null;
  }

  private recipe(r: XmlNode): TemplateVars {
    const og = num(r.OG) ?? num(r.EST_OG);
    const fg = num(r.FG) ?? num(r.EST_FG);
    const abv = num(r.ABV) ?? num(r.EST_ABV) ?? (og && fg ? (og - fg) * 131.25 : null);
    const srm = num(r.EST_COLOR);

    return {
      name: str(r.NAME) || 'Untitled recipe',
      style: str(node(r.STYLE).NAME),
      type: str(r.TYPE),
      brewer: str(r.BREWER),
      og: og ? og.toFixed(3) : '-',
      fg: fg ? fg.toFixed(3) : '-',
      abv: abv ? `${abv.toFixed(1)}%` : '-',
      ibu: num(r.IBU) === null ? '-' : round(num(r.IBU) as number, 0),
      batch: or(num(r.BATCH_SIZE), volume),
      boil: or(num(r.BOIL_TIME), (m) => `${round(m, 0)} min`),
      colour: or(srm, (s) => `${round(s, 0)} SRM / ${round(s * 1.97, 0)} EBC`),
      efficiency: or(num(r.EFFICIENCY), (e) => `${round(e, 0)}%`),
      fermentables: this.fermentables(items(r.FERMENTABLES, 'FERMENTABLE')),
      hops: items(r.HOPS, 'HOP').map((h) => ({
        name: str(h.NAME),
        amount: or(num(h.AMOUNT), weight),
        alpha: or(num(h.ALPHA), (a) => `${round(a, 1)}%`),
        when: hopTiming(str(h.USE), num(h.TIME) ?? 0),
      })),
      miscs: items(r.MISCS, 'MISC').map((m) => ({
        name: str(m.NAME),
        amount: or(num(m.AMOUNT), str(m.AMOUNT_IS_WEIGHT).toUpperCase() === 'TRUE' ? weight : volume),
        when: str(m.USE) === 'Boil' ? `${round(num(m.TIME) ?? 0, 0)} min` : str(m.USE),
      })),
      mash: items(node(r.MASH).MASH_STEPS, 'MASH_STEP').map((s) => ({
        name: str(s.NAME),
        temp: or(num(s.STEP_TEMP), (t) => `${round(t, 0)}°C`),
        time: or(num(s.STEP_TIME), (m) => `${round(m, 0)} min`),
      })),
      yeasts: items(r.YEASTS, 'YEAST').map((y) => ({
        name: str(y.NAME),
        product: [str(y.LABORATORY), str(y.PRODUCT_ID)].filter(Boolean).join(' '),
      })),
      primary: [
        or(num(r.PRIMARY_TEMP), (t) => `${round(t, 0)}°C`, ''),
        or(num(r.PRIMARY_AGE), (d) => `${round(d, 0)} days`, ''),
      ]
        .filter(Boolean)
        .join(', '),
      notes: str(r.NOTES)
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean),
    };
  }

  /** Each fermentable with its share of the grist by weight. */
  private fermentables(list: XmlNode[]) {
    const total = list.reduce((sum, f) => sum + (num(f.AMOUNT) ?? 0), 0);

    return list.map((f) => {
      const kg = num(f.AMOUNT);

      return {
        name: str(f.NAME),
        amount: or(kg, weight),
        percent: kg && total ? `${round((kg / total) * 100, 0)}%` : '',
      };
    });
  }
}

/** When a hop goes in, short enough for a narrow column: "60 min", "Dry 3d", "FWH". */
function hopTiming(use: string, minutes: number): string {
  switch (use) {
    case 'Boil':
      return `${round(minutes, 0)} min`;
    case 'Dry Hop':
      return `Dry ${round(minutes / MINUTES_PER_DAY, 0)}d`;
    case 'First Wort':
      return 'FWH';
    case 'Aroma':
      return minutes > 0 ? `Aroma ${round(minutes, 0)}` : 'Flameout';
    default:
      return use;
  }
}

function node(value: unknown): XmlNode {
  return value !== null && typeof value === 'object' ? (value as XmlNode) : {};
}

function items(wrapper: unknown, tag: string): XmlNode[] {
  const list = node(wrapper)[tag];

  return Array.isArray(list) ? list.map(node) : [];
}

function str(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

/** BeerXML numbers sometimes carry units ("32.4 IBUs", "9.5 SRM"), so read the leading number. */
function num(value: unknown): number | null {
  const n = Number.parseFloat(str(value));

  return Number.isFinite(n) ? n : null;
}

/** Formats a value that may be missing. */
function or(value: number | null, format: (n: number) => string, missing = '-'): string {
  return value === null ? missing : format(value);
}
