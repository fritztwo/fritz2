# fritz2 Website

Sources of [www.fritz2.dev](https://www.fritz2.dev), built with [11ty](https://www.11ty.dev/) and
[tailwindcss](https://tailwindcss.com/).

| Folder / File         | Content                                                                 |
|-----------------------|-------------------------------------------------------------------------|
| `src/pages/docs`      | the documentation                                                       |
| `src/pages/headless`  | the documentation of the headless components                            |
| `src/blog/posts`      | the blog posts                                                          |
| `src/_data`           | global data, `fritz2.json` is written by Gradle (`metadataToWww`)       |
| `src/styles/main.css` | tailwind entry point including the theme (colors, fonts)                |
| `eleventy.config.js`  | 11ty configuration (markdown plugins, filters, local dev server)        |

## Blog posts

The landing page shows the newest post (by its `date`) in the section "Latest Blog Article". Set `teaser: true` in
the front matter of a post to additionally show a small teaser at the top of the landing page as long as the post is
the newest one:

```
---
layout: layouts/post.njk
image: some-title-image.jpg
type: article
title: Some title
description: "Some description"
date: 2026-12-24
author: some-github-user
readtime: 5
teaser: true
---
```

## Prerequisites

Node.js 22 or newer.

```
npm install
```

On Windows use the git bash as shell for the npm scripts:

```
npm config set script-shell "C:\\Program Files\\git\\bin\\bash.exe"
```

## Run locally

Builds the CSS and the pages, watches for changes and serves on http://localhost:9090

```
npm run serve
```

The pages embed the Kotlin/JS demos (`/headless-demo`, `/snippets`, `/examples/*`) and link to the API docs (`/api`).
The dev server serves them right from their Gradle build folders, so build them before starting the server if
you need them:

```
./gradlew build dokkaGenerateHtml
```

## Create a production build

```
npm run build
```

The result is written to `_site`. The GitHub workflows copy the Kotlin/JS distributions and the API docs into it
afterwards.
