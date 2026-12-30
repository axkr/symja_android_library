## HumpEqual

```
HumpEqual(x, y, ...)

x ≏ y
```

> is the infix operator `≏`, also written `\[HumpEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≏ y ≏ z` is the single call `HumpEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≏ b ≏ c)
HumpEqual(a, b, c)

>> HumpEqual(a, b)
a≏b
```
