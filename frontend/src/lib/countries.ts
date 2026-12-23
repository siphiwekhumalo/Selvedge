/** ISO 3166-1 alpha-2 countries with English names, sorted by name, South Africa first. */
const NOT_COUNTRIES = new Set(['EU', 'EZ', 'UN', 'QO', 'ZZ', 'XA', 'XB', 'XK']);

function build(): { code: string; name: string }[] {
  const names = new Intl.DisplayNames(['en'], { type: 'region', fallback: 'none' });
  const list: { code: string; name: string }[] = [];
  for (let a = 65; a <= 90; a++) {
    for (let b = 65; b <= 90; b++) {
      const code = String.fromCharCode(a, b);
      if (NOT_COUNTRIES.has(code)) continue;
      let name: string | undefined;
      try {
        name = names.of(code);
      } catch {
        name = undefined;
      }
      if (name && name !== code) list.push({ code, name });
    }
  }
  list.sort((x, y) => x.name.localeCompare(y.name));
  const za = list.findIndex((c) => c.code === 'ZA');
  if (za > 0) list.unshift(...list.splice(za, 1));
  return list;
}

export const countries = build();

export function countryName(code?: string | null): string {
  if (!code) return '—';
  return countries.find((c) => c.code === code)?.name ?? code;
}
