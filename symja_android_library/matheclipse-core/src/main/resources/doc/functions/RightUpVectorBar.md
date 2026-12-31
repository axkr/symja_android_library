## RightUpVectorBar

```
RightUpVectorBar(x, y, ...)

x ⥔ y
```

> is the infix operator `⥔`, also written `\[RightUpVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥔ y ⥔ z` is the single call `RightUpVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥔ b ⥔ c)
RightUpVectorBar(a, b, c)

>> RightUpVectorBar(a, b)
a⥔b
```
