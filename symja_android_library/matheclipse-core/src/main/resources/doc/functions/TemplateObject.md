## TemplateObject

```
TemplateObject(expr)
```

> is a template expression; `TemplateApply(TemplateObject(expr), args)` fills its `TemplateSlot`s and evaluates it.

```
TemplateObject(expr)(args)
```

> is the same as `TemplateApply`.

`TemplateObject` has the attribute `HoldAllComplete`.

### Examples

```
>> TemplateApply(TemplateObject({TemplateSlot(1), TemplateSlot(1)^2}), {3})
{3,9}

>> TemplateObject({TemplateSlot("a") + 1})[<|"a" -> 4|>]
{5}
```

### Related terms 
[TemplateApply](TemplateApply.md), [StringTemplate](StringTemplate.md), [TemplateSlot](TemplateSlot.md), [TemplateExpression](TemplateExpression.md), [TemplateSequence](TemplateSequence.md), [FileTemplate](FileTemplate.md), [XMLTemplate](XMLTemplate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TemplateObject](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4556)
