## RightDownTeeVector

```
RightDownTeeVector(x, y, ...)

x ⥝ y
```

> is the infix operator `⥝`, also written `\[RightDownTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥝ y ⥝ z` is the single call `RightDownTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥝ b ⥝ c)
RightDownTeeVector(a, b, c)

>> RightDownTeeVector(a, b)
a⥝b
```
