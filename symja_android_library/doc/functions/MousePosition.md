## MousePosition

```
MousePosition()
```

> gives the position of the mouse at an event, in the coordinates of the graphics. `MousePosition("Graphics")` does the same.

`MousePosition` has no evaluation of its own. It is replaced in the actions of an `EventHandler` or a `ClickPane`. `MousePosition(kind, default)` gives `default` if there is no position.

### Related terms
[EventHandler](EventHandler.md), `ClickPane`, `MouseAnnotation`
