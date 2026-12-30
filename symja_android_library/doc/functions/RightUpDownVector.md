## RightUpDownVector

```
RightUpDownVector(x, y, ...)

x ⥏ y
```

> is the infix operator `⥏`, also written `\[RightUpDownVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥏ y ⥏ z` is the single call `RightUpDownVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥏ b ⥏ c)
RightUpDownVector(a, b, c)

>> RightUpDownVector(a, b)
a⥏b
```
