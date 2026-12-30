## HTTPResponse

```
HTTPResponse(body, <|"StatusCode" -> code, "Headers" -> headers, ...|>)
```

> what a server answered: `URLRead` gives `HTTPResponse(ByteArray(...), <|"Headers" -> {{"name", "value"}, ...}, "StatusCode" -> code, "Cookies" -> {...}|>, CharacterEncoding -> Automatic)`, with the header names in lower case. A response written with a string body becomes one with the bytes of the string and `CharacterEncoding -> "UTF-8"`. Without a status code it is `200`.

```
HTTPResponse(...)["prop"]
HTTPResponse(...)[{"prop1", "prop2", ...}]
```

> a property of the response, or an association of several. `HTTPResponse(...)["Properties"]` lists them: `"Body"` (the body as a string, decoded in the character encoding), `"BodyByteArray"`, `"BodyBytes"`, `"CharacterEncoding"` (the one of the option, else of the `Content-Type`, else `"utf-8"`, in lower case), `"ContentType"`, `"Headers"` (a list of rules with lower-case names), `"StatusCode"`, `"StatusCodeDescription"` and `"Version"`. `"Cookies"` gives the list of cookies. An unknown property prints `HTTPResponse::notprop`.

### Examples

```
>> r = HTTPResponse("lost", <|"StatusCode" -> 404, "Headers" -> {"Content-Type" -> "text/plain"}|>);

>> r[{"StatusCode", "StatusCodeDescription", "Body", "ContentType"}]
<|StatusCode->404,StatusCodeDescription->Not Found,Body->lost,ContentType->text/plain|>

>> HTTPResponse(ByteArray({71, 97, 117, 115, 115}))["Body"]
Gauss
```

### Related terms
[HTTPRequest](HTTPRequest.md), [URLRead](URLRead.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HTTPResponse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HTTPFunctions.java#L109)
