## DotEqual

```
DotEqual(x, y, ...)

x ≐ y
```

> is the infix operator `≐`, also written `\[DotEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≐ y ≐ z` is the single call `DotEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≐ b ≐ c)
DotEqual(a, b, c)

>> DotEqual(a, b)
a≐b
```
