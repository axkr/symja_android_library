## EventHandler

```
EventHandler(expr, {"event1" :> action1, ...})
```

> shows `expr` and evaluates an action when an event such as `"MouseClicked"` happens on it.

`EventHandler` has no evaluation of its own. The events are handled when a web page made by Symja shows the expression.

See
* [Wikipedia - Event-driven programming](https://en.wikipedia.org/wiki/Event-driven_programming)

### Examples

```
>> EventHandler("tap", {"MouseClicked" :> Print("hit")})
EventHandler(tap,{MouseClicked:>Print(hit)})
```

### Related terms
[MousePosition](MousePosition.md), `Button`, `ClickPane`, `Dynamic`
