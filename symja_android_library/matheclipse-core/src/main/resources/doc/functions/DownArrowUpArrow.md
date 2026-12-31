## DownArrowUpArrow

```
DownArrowUpArrow(x, y, ...)

x ⇵ y
```

> is the infix operator `⇵`, also written `\[DownArrowUpArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇵ y ⇵ z` is the single call `DownArrowUpArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇵ b ⇵ c)
DownArrowUpArrow(a, b, c)

>> DownArrowUpArrow(a, b)
a⇵b
```
