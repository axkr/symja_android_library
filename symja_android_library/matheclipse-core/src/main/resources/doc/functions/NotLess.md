## NotLess

```
NotLess(x, y, ...)

x ≮ y
```

> is the infix operator `≮`, also written `\[NotLess]`. It has no built-in meaning, so it stays unevaluated.

`x ≮ y ≮ z` is the single call `NotLess(x, y, z)`.

### Examples

```
>> FullForm(a ≮ b ≮ c)
NotLess(a, b, c)

>> NotLess(a, b)
a≮b
```
