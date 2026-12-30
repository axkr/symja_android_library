## LeftArrow

```
LeftArrow(x, y, ...)

x ← y
```

> is the infix operator `←`, also written `\[LeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ← y ← z` is the single call `LeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ← b ← c)
LeftArrow(a, b, c)

>> LeftArrow(a, b)
a←b
```
