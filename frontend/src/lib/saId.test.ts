import { describe, expect, it } from 'vitest';
import { saIdDateOfBirth, saIdProblem } from './saId';

const today = new Date(2027, 3, 1);

describe('saIdProblem', () => {
  it('accepts a well-formed number, ignoring spaces', () => {
    expect(saIdProblem('800101 5009 087', today)).toBeNull();
  });
  it('rejects the wrong length', () => {
    expect(saIdProblem('800101500908', today)).toMatch(/13 digits/);
  });
  it('rejects a bad check digit', () => {
    expect(saIdProblem('8001015009088', today)).toMatch(/check digit/);
  });
  it('rejects an impossible date', () => {
    expect(saIdProblem('8002305009087', today)).toMatch(/date of birth/);
  });
});

describe('saIdDateOfBirth', () => {
  it('reads two-digit years relative to today', () => {
    expect(saIdDateOfBirth('1005050000000', today)).toBe('2010-05-05');
    expect(saIdDateOfBirth('4505050000000', today)).toBe('1945-05-05');
  });
});
