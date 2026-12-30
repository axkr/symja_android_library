## NotTildeFullEqual

```
NotTildeFullEqual(x, y, ...)

x ≇ y
```

> is the infix operator `≇`, also written `\[NotTildeFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≇ y ≇ z` is the single call `NotTildeFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≇ b ≇ c)
NotTildeFullEqual(a, b, c)

>> NotTildeFullEqual(a, b)
a≇b
```
