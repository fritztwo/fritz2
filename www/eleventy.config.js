import fs from 'node:fs';
import path from 'node:path';

import markdownIt from 'markdown-it';
import markdownItKbd from 'markdown-it-kbd';
import markdownItAnchor from 'markdown-it-anchor';
import markdownItContainer from 'markdown-it-container';
import markdownItImsize from 'markdown-it-imsize';
import markdownItIframe from './markdown-it-iframe.js';
import {toc} from './toc.js';

import heroiconsPlugin from 'eleventy-plugin-heroicons';
import syntaxhighlightPlugin from '@11ty/eleventy-plugin-syntaxhighlight';
import navigationPlugin from '@11ty/eleventy-navigation';

/**
 * The Kotlin/JS distributions (demos, snippets, examples) and the API docs are built by Gradle and
 * copied into `_site` by the GitHub workflows after the 11ty build. For local development
 * (`npm run serve`) we serve them directly from their build folders instead.
 */
function kotlinDistributions() {
    const examplesDir = path.join(import.meta.dirname, '../examples');
    const examples = fs.readdirSync(examplesDir, {withFileTypes: true})
        .filter(entry => entry.isDirectory())
        .map(dir => [`../examples/${dir.name}/build/dist/js/productionExecutable`, `examples/${dir.name}`]);

    return Object.fromEntries([
        ['../headless-demo/build/dist/js/productionExecutable', 'headless-demo'],
        ['../snippets/build/dist/js/productionExecutable', 'snippets'],
        ['../build/dokka/html', 'api'],
        ...examples
    ]);
}

export default function (config) {

    config.addPlugin(navigationPlugin);
    config.addPlugin(heroiconsPlugin, {
        errorOnMissing: true
    });
    config.addPlugin(syntaxhighlightPlugin);

    config.addPassthroughCopy('src/assets');
    config.addPassthroughCopy('src/img');
    config.addPassthroughCopy({'src/icon': '.'});
    config.addPassthroughCopy({'src/scripts/main.js': 'assets/main.js'});

    if (process.env.ELEVENTY_RUN_MODE === 'serve') {
        const distributions = kotlinDistributions();
        config.addPassthroughCopy(distributions);
        // served as they are, rebuilding them is up to Gradle
        Object.keys(distributions).forEach(dir => config.watchIgnores.add(`${dir}/**`));
    }

    config.setServerOptions({
        port: 9090,
        // the CSS is built by the tailwind CLI directly into the output folder
        watch: ['_site/assets/main.css']
    });

    // https://html.spec.whatwg.org/multipage/common-microsyntaxes.html#valid-date-string
    config.addFilter('htmlDateString', (date) => date.toISOString().slice(0, 10));

    config.addFilter('readableDate', (date) => date.toISOString().slice(0, 10).split('-').reverse().join('-'));

    config.addShortcode('year', () => `${new Date().getFullYear()}`);

    // Markdown
    config.setLibrary(
        'md',
        markdownIt()
            .use(markdownItAnchor)
            .use(markdownItKbd)
            .use(markdownItContainer, 'info')
            .use(markdownItContainer, 'warning')
            .use(markdownItImsize)
            .use(markdownItIframe, {width: 250, height: 250})
    );

    config.addFilter('toc', html => toc(html, {levels: [2, 3, 4], wrapperClass: 'toc'}));

    return {
        dir: {input: 'src', output: '_site'}
    };
}
