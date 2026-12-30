## NotLessEqual

```
NotLessEqual(x, y, ...)

x ≰ y
```

> is the infix operator `≰`, also written `\[NotLessEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≰ y ≰ z` is the single call `NotLessEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≰ b ≰ c)
NotLessEqual(a, b, c)

>> NotLessEqual(a, b)
a≰b
```
