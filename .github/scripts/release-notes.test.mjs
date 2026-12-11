// node --test .github/scripts/*.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { label } from './release-notes.mjs';

const hash = (n) => String(n).repeat(40).slice(0, 40);
const line = (scope, text, n) => `* ${scope ? `**${scope}:** ` : ''}${text} ([${hash(n).slice(0, 7)}](https://github.com/o/r/commit/${hash(n)}))`;

test('changes without their app get it from the files they changed', () => {
    const apps = { [hash(1)]: ['Instagram'], [hash(2)]: ['YouTube Music', 'Instagram'], [hash(3)]: [] };
    const notes = [
        '### Bug Fixes',
        '',
        line('Instagram - Mascot', 'Already named', 4),
        line(null, 'No scope', 1),
        line('Glass', 'Two apps, listed under each', 2),
        line('Docs', 'No app files, left alone', 3),
        '* A line without a commit link',
    ].join('\n');
    const { notes: labelled, changed } = label(notes, (h) => new Set(apps[h]));
    assert.equal(changed, 2);
    assert.equal(labelled, [
        '### Bug Fixes',
        '',
        line('Instagram - Mascot', 'Already named', 4),
        line('Instagram', 'No scope', 1),
        line('Instagram - Glass', 'Two apps, listed under each', 2),
        line('YouTube Music - Glass', 'Two apps, listed under each', 2),
        line('Docs', 'No app files, left alone', 3),
        '* A line without a commit link',
    ].join('\n'));
});

test('a commit that can\'t be read is left as it is', () => {
    const notes = line('Glass', 'Gone from history', 5);
    const { notes: labelled, changed } = label(notes, () => {
        throw new Error('bad object');
    });
    assert.equal(changed, 0);
    assert.equal(labelled, notes);
});
