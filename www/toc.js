// Builds a nested table of contents from the headings of the rendered markdown.
//
// Replaces the unmaintained `eleventy-plugin-toc`, which pulled in a vulnerable `cheerio` tree.
// The headings are created by markdown-it together with markdown-it-anchor, so they always look like
// `<h2 id="some-id" tabindex="-1">Some <code>text</code></h2>` and fit on one line.
//
// Example output for `## Overview` and `### Lenses`:
//
//   <nav class="toc"><ul><li><a href="#overview">Overview</a><ul><li><a href="#lenses">Lenses</a></li></ul></li></ul></nav>

const HEADING = /<h([1-6])\s+id="([^"]+)"[^>]*>(.*?)<\/h\1>/g;

const decode = html => html
    .replace(/<[^>]*>/g, '')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, '&');

const escape = text => text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');

const renderList = entries => entries.length === 0
    ? ''
    : `<ul>${entries.map(e => `<li><a href="#${e.id}">${escape(e.text)}</a>${renderList(e.children)}</li>`).join('')}</ul>`;

export function toc(html, {levels = [2, 3, 4], wrapperClass = 'toc'} = {}) {
    const root = {level: 0, children: []};
    const stack = [root];

    for (const [, level, id, inner] of String(html ?? '').matchAll(HEADING)) {
        const entry = {level: Number(level), id, text: decode(inner).trim(), children: []};
        if (!levels.includes(entry.level)) continue;
        while (stack.at(-1).level >= entry.level) stack.pop();
        stack.at(-1).children.push(entry);
        stack.push(entry);
    }

    return root.children.length === 0 ? '' : `<nav class="${wrapperClass}">${renderList(root.children)}</nav>`;
}
