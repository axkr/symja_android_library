## RightArrowBar

```
RightArrowBar(x, y, ...)

x ⇥ y
```

> is the infix operator `⇥`, also written `\[RightArrowBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⇥ y ⇥ z` is the single call `RightArrowBar(x, y, z)`.

### Examples

```
>> FullForm(a ⇥ b ⇥ c)
RightArrowBar(a, b, c)

>> RightArrowBar(a, b)
a⇥b
```
