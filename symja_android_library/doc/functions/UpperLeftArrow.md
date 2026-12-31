## UpperLeftArrow

```
UpperLeftArrow(x, y, ...)

x ↖ y
```

> is the infix operator `↖`, also written `\[UpperLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↖ y ↖ z` is the single call `UpperLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↖ b ↖ c)
UpperLeftArrow(a, b, c)

>> UpperLeftArrow(a, b)
a↖b
```
