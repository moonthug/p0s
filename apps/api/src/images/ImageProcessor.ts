import sharp from 'sharp';

import type { ImageMode } from '@p0s/shared';

import { ImageTooLongError } from './ImageTooLongError';

export type ImageOptions = {
  mode: ImageMode;
  /** Printed width as a percentage of the paper width */
  widthPercent: number;
  rotate: 0 | 90 | 180 | 270;
  /** Skip the length guard */
  force: boolean;
};

export type ProcessedImage = {
  /** Greyscale PNG at print resolution; ReceiptLine turns it black and white */
  png: Buffer;
  height: number;
  mode: Exclude<ImageMode, 'auto'>;
  lengthCm: number;
  tooLong: boolean;
};

/** Printable width of the TM-T20II: 576 dots across 72 mm. */
const PAPER_DOTS = 576;
const DOTS_PER_CM = 80;
/** Above this, an image is rejected unless forced (~25 cm of paper). */
const MAX_DOTS = 2000;
/** Greyscale entropy above which an image is treated as a photo rather than line art. */
const PHOTO_ENTROPY = 5;
/** sharp's default density for vector input, and the most it accepts. */
const SVG_DPI = 72;
const MAX_SVG_DENSITY = 100_000;

/** Prepares an uploaded image for the printer: orient, flatten, greyscale, fit to the paper. */
export class ImageProcessor {
  async process(input: Buffer, options: ImageOptions): Promise<ProcessedImage> {
    const width = Math.round((PAPER_DOTS * options.widthPercent) / 100);
    const density = await this.svgDensity(input, width, options.rotate);

    const pipeline = sharp(input, { density })
      .autoOrient()
      .rotate(options.rotate)
      .flatten({ background: '#ffffff' })
      .greyscale()
      .normalise()
      .resize({ width, withoutEnlargement: true });

    const { data, info } = await pipeline.png().toBuffer({ resolveWithObject: true });

    const lengthCm = info.height / DOTS_PER_CM;
    const tooLong = info.height > MAX_DOTS;

    if (tooLong && !options.force) {
      throw new ImageTooLongError(lengthCm);
    }

    return { png: data, height: info.height, mode: await this.resolveMode(data, options.mode), lengthCm, tooLong };
  }

  /**
   * SVGs have no pixels of their own: sharp draws them at 72 dpi, so a small one would print small (resizing never
   * enlarges). Draw them at the density that makes them exactly as wide as the print instead.
   */
  private async svgDensity(input: Buffer, width: number, rotate: ImageOptions['rotate']): Promise<number> {
    const meta = await sharp(input).metadata();

    if (meta.format !== 'svg' || !meta.width || !meta.height) {
      return SVG_DPI;
    }

    const across = rotate % 180 === 0 ? meta.width : meta.height;

    return Math.min(Math.max((SVG_DPI * width) / across, 1), MAX_SVG_DENSITY);
  }

  /** Photos have a wide spread of greys; logos, screenshots and QR codes have few. */
  private async resolveMode(png: Buffer, mode: ImageMode): Promise<ProcessedImage['mode']> {
    if (mode !== 'auto') {
      return mode;
    }

    const { entropy } = await sharp(png).stats();

    return entropy > PHOTO_ENTROPY ? 'photo' : 'line';
  }
}
