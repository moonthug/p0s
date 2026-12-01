import { describe, expect, it } from 'vitest';

import { BeerXmlModule } from '../src/modules/beerxml/BeerXmlModule';
import { SAMPLE_RECIPE } from '../src/modules/beerxml/sampleRecipe';
import { TemplateRenderer } from '../src/templates/TemplateRenderer';

const module = new BeerXmlModule();

const varsOf = (xml: string) => {
  const receipts = module.match(xml);

  if (!receipts?.[0] || !('vars' in receipts[0])) {
    throw new Error('expected a recipe');
  }

  return receipts[0].vars;
};

const recipe = (fields: string) => `<RECIPES><RECIPE><NAME>Test</NAME>${fields}</RECIPE></RECIPES>`;

describe('BeerXmlModule', () => {
  it('ignores text that is not BeerXML', () => {
    expect(module.match('Buy milk')).toBeNull();
    expect(module.match('<note><to>Sam</to></note>')).toBeNull();
    expect(module.match('<RECIPES><RECIPE><NAME>Unclosed</RECIPES>')).toBeNull();
    expect(module.match('<RECIPES></RECIPES>')).toBeNull();
  });

  it('reads a recipe into the template variables', () => {
    const vars = varsOf(SAMPLE_RECIPE);

    expect(vars).toMatchObject({
      name: 'Burton Ale',
      style: 'English IPA',
      type: 'All Grain',
      brewer: 'Brad Smith',
      og: '1.056',
      fg: '1.015',
      abv: '5.4%',
      ibu: '32',
      batch: '18.9 L',
      boil: '60 min',
      colour: '10 SRM / 19 EBC',
      efficiency: '72%',
      primary: '19°C, 14 days',
      notes: ['Rack to secondary after a week.', 'Dry hop for three days before packaging.'],
    });
    expect(vars.fermentables).toEqual([
      { name: 'Pale Malt (2 row) UK', amount: '4.54 kg', percent: '89%' },
      { name: 'Crystal Malt - 60L', amount: '340 g', percent: '7%' },
      { name: 'Torrified Wheat', amount: '230 g', percent: '5%' },
    ]);
    expect(vars.hops).toEqual([
      { name: 'Goldings, East Kent', amount: '64 g', alpha: '5%', when: '60 min' },
      { name: 'Fuggles', amount: '28 g', alpha: '4.5%', when: 'Flameout' },
      { name: 'Goldings, East Kent', amount: '28 g', alpha: '5%', when: 'Dry 3d' },
    ]);
    expect(vars.yeasts).toEqual([{ name: 'Burton Ale', product: 'White Labs WLP023' }]);
    expect(vars.mash).toEqual([
      { name: 'Mash In', temp: '67°C', time: '60 min' },
      { name: 'Mash Out', temp: '75°C', time: '10 min' },
    ]);
  });

  it('makes one receipt per recipe', () => {
    const two = `<RECIPES>${recipe('').slice(9, -10)}<RECIPE><NAME>Second</NAME></RECIPE></RECIPES>`;

    expect(module.match(two)).toHaveLength(2);
  });

  it('works out ABV from the gravities when the file has none', () => {
    expect(varsOf(recipe('<OG>1.050</OG><FG>1.010</FG>')).abv).toBe('5.3%');
  });

  it('accepts lower-case tags and a bare RECIPE', () => {
    expect(varsOf('<recipe><name>Lower</name><og>1.040</og></recipe>')).toMatchObject({ name: 'Lower', og: '1.040' });
  });

  it('decodes character references', () => {
    const vars = varsOf(
      recipe('<BREWER>Sam&#32;&amp;&#x20;Jo</BREWER><NOTES>Mash at 67&#176;C&#xD;&#xA;Then boil</NOTES>'),
    );

    expect(vars).toMatchObject({ brewer: 'Sam & Jo', notes: ['Mash at 67°C', 'Then boil'] });
  });

  it('shows a dash for missing numbers and leaves lists empty', () => {
    expect(varsOf(recipe(''))).toMatchObject({ og: '-', abv: '-', ibu: '-', hops: [], fermentables: [], notes: [] });
  });

  it('provides a template that renders its own sample', () => {
    const doc = new TemplateRenderer().render(module.template.body, module.template.sample);

    expect(doc).toContain('^^^Burton Ale');
    expect(doc).toContain('|Goldings, East Kent | 64 g| 5%| 60 min|');
  });
});
