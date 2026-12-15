---
title: Tooltip
description: "A tooltip is a small floating container that is displayed next to the element it describes whenever it gets
hovered using a pointer device."
layout: layouts/docs.njk
permalink: /headless/tooltip/
eleventyNavigation:
    key: tooltip
    title: Tooltip
    parent: headless
    order: 120
teaser: true
demoHash: tooltip
demoHeight: 18rem
---

## Basic Example

Adding a tooltip to an existing `Tag` (a standard HTML-tag or one built by a headless component) is straightforward.
Just call the `tooltip`-factory function on the `Tag` you want to describe:

````kotlin
button {
    + "some button"
}.tooltip {
    + "some description"
}
````

Of course, you can style your tooltip by adding CSS classes, add an id and specify the `Tag` that is rendered, like you
are used to from other headless components, in case you don't want an `HTMLDivElement`.

::: warning
**Beware:** The `tooltip`-function should be called, when the `Tag` it is called on has already been added to its
parent in the DOM. Therefore, call it on the result of the factory function used to create the `Tag` you want to
describe - either directly or using a scope-method like `apply`.
:::

::: info
Do not forget to include a `portalRoot()`-call at the end of your initial `RenderContext` as explained
[here](/headless/#portalling)!
:::

## Transitions

Showing and hiding the tooltip can easily be animated with the help of `transition`. The tooltip shows up while the
mouse is over its reference element, so the same events control the transition:

```kotlin
val reference = button {
    + "some button"
}

reference.tooltip {
    +"some description"

    transition(
        merge(reference.mouseenters.map { true }, reference.mouseleaves.map { false }),
        enter = "transition duration-100 ease-out",
        enterStart = "opacity-0",
        enterEnd = "opacity-100",
        leave = "transition duration-100 ease-in",
        leaveStart = "opacity-100",
        leaveEnd = "opacity-0"
    )
}
```

## Positioning

A `tooltip` is a [`PopUpPanel`](/headless/#floating-content---popuppanel) and therefore provides in its scope some
configuration options, e.g. to control the position or distance of the tooltip box from the reference element:

```kotlin
button {
    + "some button"
}.tooltip {
    + "some description"

    placement = PlacementValues.top
    addMiddleware(offset(20))
}
```

## Arrow

An arrow pointing to the `Tag` the `tooltip` is called on can easily be added:

```kotlin
button {
    + "some button"
}.tooltip {
    +"some description"
    arrow()
}
```

By default, the arrow is 8 pixels wide and inherits the background-color from the `tooltip`, but its size and offset can
be adapted:

```kotlin
arrow("h-3 w-3", 8)
```


## Mouse Interaction

The `tooltip` is shown whenever the mouse enters the `Tag` it is called on and is hidden again when the mouse leaves
the `Tag`.

## API

### Summary / Sketch

```kotlin
Tag<HTMLElement>.tooltip() {
    // inherited by `PopUpPanel`
    var size: PopUpPanelSize
    var placement: Placement
    var strategy: Strategy
    var middleware: Array<Middleware>
    fun addMiddleware(middleware: Middleware): Unit
    fun arrow(size: String = "popup-arrow-default", offset: Int = 5): Unit
}
```


### tooltip

Parameters: `classes`, `id`, `scope`, `tag`, `initialize`

Default-Tag: `div`

| Scope property | Typ                 | Description                                                                                                                                                                                     |
|----------------|---------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `size`         | `PopUpPanelSize`    | Defines the width restriction of the tooltip relative to the reference element: `PopUpPanelSize.Min`, `Max`, `Exact` or `None`. Default is `PopUpPanelSize.None`.                              |
| `placement`    | `Placement`         | Defines the position of the building block, e.g. `PlacementValues.top`, `PlacementValues.bottomStart`, etc. Default is `PlacementValues.bottom`.                                               |
| `strategy`     | `Strategy`          | Determines whether the block should be positioned `StrategyValues.absolute` or `StrategyValues.fixed` (default).                                                                              |
| `middleware`   | `Array<Middleware>` | [Floating UI](https://floating-ui.com/docs/middleware) middlewares that modify the positioning. Contains `flip()` by default; add further ones like `offset(10)` for the distance via `addMiddleware`. |
