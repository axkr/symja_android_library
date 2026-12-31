## TemplateExpression

```
TemplateExpression(expr)
```

> is a part of a template which is evaluated with the slots filled when the template is applied.

### Examples

```
>> TemplateApply(TemplateObject(f(TemplateExpression(TemplateSlot(1) + TemplateSlot(2)))), {2, 5})
f(7)
```

### Related terms 
[TemplateApply](TemplateApply.md), [StringTemplate](StringTemplate.md), [TemplateObject](TemplateObject.md), [TemplateSlot](TemplateSlot.md), [TemplateSequence](TemplateSequence.md), [FileTemplate](FileTemplate.md), [XMLTemplate](XMLTemplate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TemplateExpression](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4927)
