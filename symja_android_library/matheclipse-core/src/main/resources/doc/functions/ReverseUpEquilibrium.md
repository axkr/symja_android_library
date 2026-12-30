## ReverseUpEquilibrium

```
ReverseUpEquilibrium(x, y, ...)

x ⥯ y
```

> is the infix operator `⥯`, also written `\[ReverseUpEquilibrium]`. It has no built-in meaning, so it stays unevaluated.

`x ⥯ y ⥯ z` is the single call `ReverseUpEquilibrium(x, y, z)`.

### Examples

```
>> FullForm(a ⥯ b ⥯ c)
ReverseUpEquilibrium(a, b, c)

>> ReverseUpEquilibrium(a, b)
a⥯b
```
