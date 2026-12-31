## TemplateSequence

```
TemplateSequence(t, list)
```

> is a part of a template which gives the sequence of the template `t` applied to each element of `list`.

```
TemplateSequence(t, list, sep)
```

> puts `sep` between the elements.

### Examples

```
>> TemplateApply(TemplateObject({TemplateSequence(TemplateSlot(1)^2, {1, 2, 3})}), {})
{1,4,9}
```

### Related terms 
[TemplateApply](TemplateApply.md), [StringTemplate](StringTemplate.md), [TemplateObject](TemplateObject.md), [TemplateSlot](TemplateSlot.md), [TemplateExpression](TemplateExpression.md), [FileTemplate](FileTemplate.md), [XMLTemplate](XMLTemplate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TemplateSequence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4927)
