## LessEqualGreater

```
LessEqualGreater(x, y, ...)

x ⋚ y
```

> is the infix operator `⋚`, also written `\[LessEqualGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ⋚ y ⋚ z` is the single call `LessEqualGreater(x, y, z)`.

### Examples

```
>> FullForm(a ⋚ b ⋚ c)
LessEqualGreater(a, b, c)

>> LessEqualGreater(a, b)
a⋚b
```
