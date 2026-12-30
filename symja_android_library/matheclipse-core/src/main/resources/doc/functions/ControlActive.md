## ControlActive

```
ControlActive(act, norm)
```

> is `act` while a control of a front end is being changed and `norm` otherwise.

An evaluation outside a front end happens while no control moves, so Symja gives `norm`. `ControlActive` holds its arguments, so `act` isn't evaluated.

### Examples

```
>> ControlActive("moving", "still")
still
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ControlActive](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ManipulateFunction.java#L307)
