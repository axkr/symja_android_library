## DoubleLongRightArrow

```
DoubleLongRightArrow(x, y, ...)

x ⟹ y
```

> is the infix operator `⟹`, also written `\[DoubleLongRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟹ y ⟹ z` is the single call `DoubleLongRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟹ b ⟹ c)
DoubleLongRightArrow(a, b, c)

>> DoubleLongRightArrow(a, b)
a⟹b
```
