## LowerLeftArrow

```
LowerLeftArrow(x, y, ...)

x ↙ y
```

> is the infix operator `↙`, also written `\[LowerLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↙ y ↙ z` is the single call `LowerLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↙ b ↙ c)
LowerLeftArrow(a, b, c)

>> LowerLeftArrow(a, b)
a↙b
```
