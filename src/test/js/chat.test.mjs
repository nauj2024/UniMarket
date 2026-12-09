import { test } from 'node:test';
import assert from 'node:assert/strict';
import { iniciales, diaDe } from '../../main/resources/static/js/chat/chat.js';

test('initials use the first letter of the first two names', () => {
    assert.equal(iniciales('Ana Rodríguez'), 'AR');
    assert.equal(iniciales('  ángela   maría pérez '), 'ÁM');
    assert.equal(iniciales('Beto'), 'B');
});

test('the message day follows Bogotá time, not UTC', () => {
    // 03:30 UTC on the 9th is still 22:30 on the 8th in Bogotá (UTC-5).
    assert.equal(diaDe('2026-12-09T03:30:00Z'), '2026-12-08');
    assert.equal(diaDe('2026-12-09T05:00:00Z'), '2026-12-09');
});

test('runs of blank lines collapse to one, single blank lines stay', async () => {
    const { limitarLineasEnBlanco } = await import('../../main/resources/static/js/chat/chat.js');
    assert.equal(limitarLineasEnBlanco('Hola\n\n\n\n\nAna'), 'Hola\n\nAna');
    assert.equal(limitarLineasEnBlanco('Hola\r\n\r\n \t\r\n\r\nAna'), 'Hola\r\n\r\nAna');
    assert.equal(limitarLineasEnBlanco('Uno\n\nDos\nTres'), 'Uno\n\nDos\nTres');
});
