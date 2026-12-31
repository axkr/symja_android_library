## RightArrowLeftArrow

```
RightArrowLeftArrow(x, y, ...)

x ⇄ y
```

> is the infix operator `⇄`, also written `\[RightArrowLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇄ y ⇄ z` is the single call `RightArrowLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇄ b ⇄ c)
RightArrowLeftArrow(a, b, c)

>> RightArrowLeftArrow(a, b)
a⇄b
```
