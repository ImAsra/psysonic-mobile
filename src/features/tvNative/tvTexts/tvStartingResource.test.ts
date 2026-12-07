import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { TV_TEXTS } from './index';

/**
 * The splash's "starting" line before the web side has sent its texts comes from the Android
 * resource `tv_starting` (`src-tauri/android/tv/res`). It must say what the TV text says, in
 * every app language: Android lint fails the TV build for a language folder of the app's
 * resources that has no `tv_starting` (MissingTranslation).
 */
const androidDir = join(process.cwd(), 'src-tauri', 'android');
const tvRes = join(androidDir, 'tv', 'res');

/** `values` for English (the default), `values-<lang>` for the others. */
const folderOf = (lang: string) => (lang === 'en' ? 'values' : `values-${lang}`);

function tvStarting(folder: string): string | null {
  const file = join(tvRes, folder, 'tv_strings.xml');
  if (!existsSync(file)) return null;
  const match = readFileSync(file, 'utf8').match(/<string name="tv_starting">([^<]*)<\/string>/);
  return match ? match[1] : null;
}

describe('tv_starting resource', () => {
  for (const [lang, texts] of Object.entries(TV_TEXTS)) {
    it(`matches the TV text in ${lang}`, () => {
      expect(tvStarting(folderOf(lang)), lang).toBe(texts.starting);
    });
  }

  it('exists for every language folder of the app resources', () => {
    const languageFolders = readdirSync(join(androidDir, 'res')).filter(f => /^values-[a-z]{2,3}$/.test(f));
    for (const folder of languageFolders) expect(tvStarting(folder), folder).not.toBeNull();
  });
});
