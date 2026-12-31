## XMLTemplate

```
XMLTemplate("xml")
```

> is an XML string template. A slot is written `` `name` `` or `<wolfram:slot id="name"/>` or `<wolfram:slot>name</wolfram:slot>`.

```
XMLTemplate(File("file"))
```

> reads the template from a file.

### Examples

```
>> TemplateApply(XMLTemplate("<p><wolfram:slot id=\"x\"/></p>"), <|"x" -> 42|>)
<p>42</p>
```

### Related terms 
[TemplateApply](TemplateApply.md), [StringTemplate](StringTemplate.md), [TemplateObject](TemplateObject.md), [TemplateSlot](TemplateSlot.md), [TemplateExpression](TemplateExpression.md), [TemplateSequence](TemplateSequence.md), [FileTemplate](FileTemplate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of XMLTemplate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4556)
