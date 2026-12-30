## Succeeds

```
Succeeds(x, y, ...)

x ≻ y
```

> is the infix operator `≻`, also written `\[Succeeds]`. It has no built-in meaning, so it stays unevaluated.

`x ≻ y ≻ z` is the single call `Succeeds(x, y, z)`.

### Examples

```
>> FullForm(a ≻ b ≻ c)
Succeeds(a, b, c)

>> Succeeds(a, b)
a≻b
```
