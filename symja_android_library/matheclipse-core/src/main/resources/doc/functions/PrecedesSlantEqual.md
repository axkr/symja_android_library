## PrecedesSlantEqual

```
PrecedesSlantEqual(x, y, ...)

x ≼ y
```

> is the infix operator `≼`, also written `\[PrecedesSlantEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≼ y ≼ z` is the single call `PrecedesSlantEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≼ b ≼ c)
PrecedesSlantEqual(a, b, c)

>> PrecedesSlantEqual(a, b)
a≼b
```
