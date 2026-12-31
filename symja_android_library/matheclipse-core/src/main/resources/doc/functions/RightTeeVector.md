## RightTeeVector

```
RightTeeVector(x, y, ...)

x ⥛ y
```

> is the infix operator `⥛`, also written `\[RightTeeVector]`. It has no built-in meaning, so it stays unevaluated.

`x ⥛ y ⥛ z` is the single call `RightTeeVector(x, y, z)`.

### Examples

```
>> FullForm(a ⥛ b ⥛ c)
RightTeeVector(a, b, c)

>> RightTeeVector(a, b)
a⥛b
```
