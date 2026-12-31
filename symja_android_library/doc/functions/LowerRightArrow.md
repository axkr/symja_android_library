## LowerRightArrow

```
LowerRightArrow(x, y, ...)

x ↘ y
```

> is the infix operator `↘`, also written `\[LowerRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↘ y ↘ z` is the single call `LowerRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↘ b ↘ c)
LowerRightArrow(a, b, c)

>> LowerRightArrow(a, b)
a↘b
```
