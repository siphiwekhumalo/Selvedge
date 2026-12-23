/**
 * Client-side mirror of the server's SA ID number check, for instant feedback while typing.
 * The server remains the authority.
 */
export function saIdProblem(raw: string, today = new Date()): string | null {
  const id = raw.replace(/\s/g, '');
  if (!/^\d{13}$/.test(id)) return 'An SA ID number has 13 digits.';
  if (!saIdDateOfBirth(id, today)) return 'The first six digits of the ID number are not a valid date of birth.';
  if (id[10] !== '0' && id[10] !== '1') return 'The 11th digit of an SA ID number must be 0 or 1.';
  if (!luhn(id)) return "The ID number's check digit is wrong. Check for a typing error.";
  return null;
}

/** ISO date of birth (yyyy-mm-dd) from the first six digits, or null if not a real past date. */
export function saIdDateOfBirth(raw: string, today = new Date()): string | null {
  const id = raw.replace(/\s/g, '');
  if (!/^\d{6}/.test(id)) return null;
  const yy = Number(id.slice(0, 2));
  const mm = Number(id.slice(2, 4));
  const dd = Number(id.slice(4, 6));
  const year = (yy > today.getFullYear() % 100 ? 1900 : 2000) + yy;
  const d = new Date(Date.UTC(year, mm - 1, dd));
  if (d.getUTCFullYear() !== year || d.getUTCMonth() !== mm - 1 || d.getUTCDate() !== dd) return null;
  const todayUtc = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
  if (d.getTime() > todayUtc) return null;
  return `${year}-${String(mm).padStart(2, '0')}-${String(dd).padStart(2, '0')}`;
}

function luhn(digits: string): boolean {
  let sum = 0;
  let double = false;
  for (let i = digits.length - 1; i >= 0; i--) {
    let d = Number(digits[i]);
    if (double) {
      d *= 2;
      if (d > 9) d -= 9;
    }
    sum += d;
    double = !double;
  }
  return sum % 10 === 0;
}
