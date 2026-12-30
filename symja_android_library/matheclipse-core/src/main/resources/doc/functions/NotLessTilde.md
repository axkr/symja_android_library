## NotLessTilde

```
NotLessTilde(x, y, ...)

x ≴ y
```

> is the infix operator `≴`, also written `\[NotLessTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≴ y ≴ z` is the single call `NotLessTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≴ b ≴ c)
NotLessTilde(a, b, c)

>> NotLessTilde(a, b)
a≴b
```
