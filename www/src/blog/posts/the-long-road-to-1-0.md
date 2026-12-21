---
layout: layouts/post.njk
image: fritz2-1-0.jpg
type: article
title: fritz2 1.0 - The long road to "done".
description: "After seven years, 22 release candidates and a fundamental rethinking of what a component is, fritz2 has
reached version 1.0. We look back on where we came from, what we learned on the way, and what comes next."
date: 2026-12-11
author: Lysander
readtime: 8
teaser: true
---

![fritz2 1.0](/img/fritz2-1-0.jpg)

<!-- TODO: set date to the actual release day -->

## TL;DR

- fritz2 **1.0** is released and available on [Maven Central](https://central.sonatype.com/search?q=dev.fritz2).
- No big bang: 1.0 is identical to RC22 except for the version number, so if you are on the last release candidate,
  upgrading is just a version bump.
- 1.0 is a promise: the API is stable, and breaking changes are reserved for future major versions.
- The journey continues: bug fixes, staying current with Kotlin and, above all, more and better headless components.

## Where we came from

In November 2019, Jens Stegemann committed the first lines of what would become fritz2. Together, Jens and Jan
Weidenhaupt wanted to solve a very practical problem at a large German insurance company: one language for backend
*and* frontend. Kotlin's multiplatform vision promised exactly that; there was only one
catch: it was barely in alpha, and there simply was no web framework built on top of it. So they wrote one.

It is easy to forget how bleeding edge this was. The very first build used Kotlin 1.3.60, the JavaScript backend was
the one that has long since been replaced by the IR compiler, coroutines and `Flow` had only just become stable, and
"Kotlin in the browser" was something most people had never even considered. Building a reactive framework on top of
`Flow` was a bet on technology that was still finding its own shape.

The bet paid off. The first public version, 0.1, appeared in February 2020, and from there things moved quickly:
stores and lenses, `handledBy`, a router, validation as a multiplatform service, a lenses generator, and, starting
with version 0.8, a complete styled component library with its own styling DSL.

Along the way, the team grew. In autumn 2020, Christian Hausknecht ([@Lysander](https://github.com/Lysander)), the
author of these lines, joined the project, followed by Hauke Sommerfeld ([@haukesomm](https://github.com/haukesomm)) in early
2021. Both have stayed with it ever since: from the styled components through the headless rework all the way to this release.

By early 2022, with version 0.14, fritz2 felt mature. Surely 1.0 was just around the corner?

## The naive part

In June 2022 we published the first release candidate for 1.0. Looking back, calling it a *release candidate* was
optimistic, to put it kindly. RC1 was not the polish before the finish line; it turned out to be the starting signal for
the most profound changes in fritz2's history.

RC1 alone threw out the entire component library we had built since 0.8. We had learned the hard way that
styled, theme-able components are not truly reusable, and we replaced them with something fundamentally different:
**headless components**. (We wrote about this shift in detail in
[an earlier article](/blog/posts/paradigm-shift-for-components/).) In the same release, `Tag` became an interface, the
package structure changed, events got a new concept and validation was rebuilt around the `ValidatingStore`.

And it did not stop there. Over the next release candidates we:

- unified the store, lens and inspector APIs and removed concepts that did not carry their weight, like repositories
  (RC2, RC3),
- reworked validation, not once, not twice, but four times (RC1, RC5, RC19 and finally RC22, more on that below),
- replaced popper.js with Floating UI and introduced portalling, so popups and dialogs finally escape any `overflow`
  (RC8),
- and, maybe most importantly, made the **lifecycle of stores explicit** (RC12): every root store is now bound to a
  `Job`, and there is no more global `handledBy` that silently keeps connections alive forever. This was a breaking
  change for almost every application, but it closed a whole class of memory and behaviour leaks.

Each of these changes came from real applications hitting real limits. In hindsight, that is exactly what release
candidates are for, even if there were a few more of them than we had planned. Twenty-two, to be precise.

## Getting quieter

Something interesting happened after RC12 in late 2023: the release notes got shorter. Much shorter.

From RC13 on, there were no more sweeping API changes. Instead, we saw bug fixes, a new serialization module, the
headless **Combobox**, lenses for sealed hierarchies, a cleaner event API with `clicks {}` and a steady march through
the Kotlin versions: 1.9, 2.0 with the new K2 compiler, 2.2 and now 2.4. RC20 and RC21 were, in essence,
Kotlin upgrades with a few small additions.

RC21 also marked a change of address: in December 2025, fritz2 moved into its own GitHub organization,
[fritztwo](https://github.com/fritztwo). This completed the handover from the founders to the current team, and we
told the full story in [Yesterday - Today - Tomorrow](/blog/posts/yesterday-today-tomorrow/).

RC22, the very last release candidate, brought one more noteworthy change, and a fitting one: validation got its
fourth and final rework. `ValidatingStore` is now an interface that offers both the current validation messages and a
`validate` handler, so validating on demand, for example when a user clicks "Save", no longer requires a custom
subclass, and the initial state is validated right away. True to our new stability promise, the previous class lives
on as a deprecated `LegacyValidatingStore`, so existing code keeps working.

RC22 also took the last chance to make breaking changes before the stability promise kicks in. A review of all places
where fritz2 creates or derives a `Job` fixed several leaks, so wherever the lifetime cannot be derived safely from a
`RenderContext`, the job is now a mandatory parameter, e.g. for `routerOf` or for a `modal` outside of a render
context. Together with the upgrade to Kotlin 2.4 and new minimum versions of kotlinx-coroutines and
kotlinx-serialization, this means that some small adjustments may be needed when coming from RC21. The release notes
of RC22 list all of them with a migration guide.

While the code changes got smaller, the documentation grew. With fewer moving parts, it finally made sense to explain
everything in depth. Starting with a complete rework in early 2023, the docs gained, among other things:

- dedicated chapters on creating and mapping stores, including lens chaining and lenses for sealed hierarchies,
- a whole new chapter on event handling, with our small DSL for keyboard shortcuts,
- documentation on validating sealed hierarchies and on dynamic metadata,
- troubleshooting tips for KSP,
- and, most recently, a recap that ties the core concepts together.

In a way, this is where most of the polishing for 1.0 actually happened.

Looking back, that is when we realized the API had settled. Not because we stopped thinking, but because the
applications built on fritz2 stopped asking for fundamental changes. That, to us, is the true definition of "ready".

So here it is: **fritz2 1.0**.

And just in time: a year ago, in [Yesterday - Today - Tomorrow](/blog/posts/yesterday-today-tomorrow/#tomorrow), we promised version 1.0 "no later
than 2026". Promise kept, if only by a few days. 😉

## What 1.0 means

Version 1.0 does not mean fritz2 is finished. It means:

- **The public API is stable.** Breaking changes are reserved for future major versions; where we have to change
  something, we will deprecate before we remove.
- **Binary compatibility is checked** on every build, as it has been since RC8.
- **fritz2 is production-proven**, which brings us to the next point.

<!-- TODO: check wording of the stability promise with the team -->

## fritz2 today

When fritz2 started, there were few alternatives for writing web frontends in Kotlin. Today the ecosystem is much
richer, with Compose for Web, Kobweb, KVision and others taking different approaches, which is a good thing for all of
us. fritz2 has found its place among them as a lightweight, reactive framework that embraces Kotlin's coroutines and
flows instead of hiding them, and that stays close to HTML and the web platform.

And it is used: the insurance company where everything began today runs **dozens of business applications**
built on fritz2, plus backend services sharing fritz2 validation. Other organizations use it in production, too. The
original dream of one language across the whole stack has become everyday reality.

<!-- OPTIONAL: a short statement from a long-time user (e.g. a team at the insurance company) could go here -->

## Thank you

fritz2 would not exist without **Jens Stegemann** ([@jwstegemann](https://github.com/jwstegemann)) and
**Jan Weidenhaupt** ([@jamowei](https://github.com/jamowei)). They had the idea, wrote the first thousands of commits,
and built a foundation solid enough to carry the project long after they moved on to new adventures. Thank you both,
once again!

Over the years, more than two dozen people have contributed code, documentation, reviews and ideas. A big thank you
goes to everyone who carried the project as part of the core team along the way.

First and foremost, Hauke Sommerfeld ([@haukesomm](https://github.com/haukesomm)), who has been part of fritz2 since early 2021 and has
left a mark on almost every corner of it: the design and implementation of the headless **Combobox**, countless
improvements to the headless components and the core, Kotlin and Gradle upgrades, the build and release pipeline,
the website and, last but not least, the move to our new GitHub organization. Thank you so much!

Many thanks as well to:

- [@metin-kale](https://github.com/metin-kale), who tackled the store lifecycle, one of the deepest changes of the
  whole RC phase,
- [@EvaBS](https://github.com/EvaBS), who helped shape the documentation,
- [@zqirui](https://github.com/zqirui), who brought fritz2 to Kotlin 2,
- [@loesking](https://github.com/loesking), for the support along the way.

fritz2 has also been lucky with its community. [@jillesvangurp](https://github.com/jillesvangurp) and the team at
FORMATION built on fritz2 early on and contributed many issues, pull requests and Kotlin upgrades along the way.
[@hpehl](https://github.com/hpehl) created a complete [PatternFly](https://github.com/patternfly-kotlin) implementation
on top of fritz2. And [@serras](https://github.com/serras), whom many of you will know from the Arrow project,
contributed the serialization module and the idea behind the new render functions.

And of course, thank you to everyone else who sent a pull request, reported a bug or started a discussion over the
years. Every single contribution made fritz2 better.

## What comes next

1.0 is a milestone, not a destination. Here is what is on our list:

- **Stability first:** fixing bugs quickly and staying current with new Kotlin releases.
- **Headless components:** this is where we see the most potential. We want to add new components, revisit the
  existing ones and improve accessibility further, with better ARIA support and keyboard handling.
- **Lenses and stores:** we have ideas for making the lenses generator more capable and the stores even more
  convenient, without giving up explicit lifecycles.
- **Documentation:** more examples and guides on building your own component library on top of headless.

## Get started

If you are new to fritz2, the [documentation](/docs) and our
[template project](https://github.com/fritztwo/fritz2-template) (or the
[tailwind variant](https://github.com/fritztwo/fritz2-tailwind-template)) are the best places to start. If you are
already using RC22, simply bump the version to `1.0`; coming from an older release candidate, have a look at the
release notes of the versions in between.

We would love to hear what you build with fritz2. Find us on [GitHub](https://github.com/fritztwo/fritz2) and let us
know!

Seven years, 22 release candidates, one 1.0. Happy coding!

*Christian Hausknecht ([@Lysander](https://github.com/Lysander)), on behalf of the fritz2 team*
