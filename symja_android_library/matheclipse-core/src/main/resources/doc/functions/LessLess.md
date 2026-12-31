## LessLess

```
LessLess(x, y, ...)

x ≪ y
```

> is the infix operator `≪`, also written `\[LessLess]`. It has no built-in meaning, so it stays unevaluated.

`x ≪ y ≪ z` is the single call `LessLess(x, y, z)`.

### Examples

```
>> FullForm(a ≪ b ≪ c)
LessLess(a, b, c)

>> LessLess(a, b)
a≪b
```
