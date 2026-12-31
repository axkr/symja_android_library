## DownArrow

```
DownArrow(x, y, ...)

x ↓ y
```

> is the infix operator `↓`, also written `\[DownArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↓ y ↓ z` is the single call `DownArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↓ b ↓ c)
DownArrow(a, b, c)

>> DownArrow(a, b)
a↓b
```
