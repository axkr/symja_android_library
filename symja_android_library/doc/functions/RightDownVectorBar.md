## RightDownVectorBar

```
RightDownVectorBar(x, y, ...)

x ⥕ y
```

> is the infix operator `⥕`, also written `\[RightDownVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥕ y ⥕ z` is the single call `RightDownVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥕ b ⥕ c)
RightDownVectorBar(a, b, c)

>> RightDownVectorBar(a, b)
a⥕b
```
