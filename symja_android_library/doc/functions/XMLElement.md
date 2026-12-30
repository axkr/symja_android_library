## XMLElement

```
XMLElement(name, {attribute -> value, ...}, {child, ...})
```

> is the symbolic form of an XML element. A name in a namespace is `{namespaceURI, localName}`. The children are elements and strings of text: CDATA sections and entities are part of the text around them, comments and processing instructions are dropped, and white space is collapsed to single spaces and trimmed, so text which is only white space between elements disappears.

`XMLElement` has no evaluation of its own.

### Examples

```
>> ImportString("<list n=\"2\"><item>p</item>q<item/></list>", "XML")
XMLObject(Document)[{},XMLElement(list,{n->2},{XMLElement(item,{},{p}),q,XMLElement(item,{},{})}),{}]

>> ImportString("<a xmlns:p=\"urn:x\"><p:b p:c=\"1\"/></a>", "XML")
XMLObject(Document)[{},XMLElement(a,{{http://www.w3.org/2000/xmlns/,p}->urn:x},{XMLElement({urn:x,b},{{urn:x,c}->1},{})}),{}]
```

### Related terms 
[XMLObject](XMLObject.md), [ImportString](ImportString.md)
