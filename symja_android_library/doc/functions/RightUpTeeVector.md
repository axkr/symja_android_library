## RightUpTeeVector

```
RightUpTeeVector(x, y, ...)

x ⥜ y
```

> is the infix operator `⥜`, also written `\[RightUpTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥜ y ⥜ z` is the single call `RightUpTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥜ b ⥜ c)
RightUpTeeVector(a, b, c)

>> RightUpTeeVector(a, b)
a⥜b
```
