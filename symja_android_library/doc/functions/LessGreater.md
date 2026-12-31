## LessGreater

```
LessGreater(x, y, ...)

x ≶ y
```

> is the infix operator `≶`, also written `\[LessGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ≶ y ≶ z` is the single call `LessGreater(x, y, z)`.

### Examples

```
>> FullForm(a ≶ b ≶ c)
LessGreater(a, b, c)

>> LessGreater(a, b)
a≶b
```
