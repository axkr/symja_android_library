## HTTPRequest

```
HTTPRequest("url")
```

> the description of a `GET` request of `"url"`. Nothing is sent; `URLRead` sends it. The form with one argument gets an empty association, `HTTPRequest("url", <||>)`. The URL may also be given as `URL("url")`. A URL without `scheme://` is an `http` URL.

```
HTTPRequest("url", <|"key" -> value, ...|>)
HTTPRequest(<|"key" -> value, ...|>)
```

> a request with the parts the association names. The keys are `"Method"` (also the symbol `Method`), `"Body"`, `"Headers"`, `"ContentType"`, `"UserAgent"`, and the parts of the URL: `"Scheme"`, `"Username"`, `"Password"`, `"Domain"`, `"Port"`, `"Path"`, `"Query"` and `"Fragment"`. They replace what the URL has. `HTTPRequest(<|...|>)` becomes `HTTPRequest(<|...|>, <||>)`.

A `"Body"` is a string (`text/plain;charset=utf-8`), a `ByteArray` or a list of bytes (`text/plain;charset=iso-8859-1`), or a list of rules or an association, which is sent as a form (`application/x-www-form-urlencoded`). A `"Query"` is a string, a list of rules or an association; a space in a key or value becomes `+`. `"Headers"` are a list of rules or an association; their names are kept in lower case. The user and password of the URL are sent as a `Basic` authorization header.

```
HTTPRequest(...)["prop"]
HTTPRequest(...)[{"prop1", "prop2", ...}]
```

> a property of the request, or an association of several. `HTTPRequest(...)["Properties"]` lists them: `"AbsoluteDomain"` and `"AbsolutePath"` (with user and password), `"Body"`, `"BodyByteArray"`, `"BodyBytes"`, `"ContentType"`, `"Cookies"`, `"Domain"`, `"FormRules"` (the rules of a form body, with their values as strings), `"Fragment"`, `"Headers"`, `"Password"`, `"Path"` (the list of segments), `"PathString"`, `"Port"`, `"Query"` (a list of rules), `"QueryString"`, `"Scheme"`, `"URL"` (without user and password), `"User"`, `"UserAgent"`, `"Username"` and `Method`. A part the request doesn't have is `None`. An unknown property prints `HTTPRequest::notprop`; in a list it is `$Failed`.

### Examples

```
>> HTTPRequest("https://maths.example/a/b?x=1#top")
HTTPRequest(https://maths.example/a/b?x=1#top,<||>)

>> r = HTTPRequest("http://maths.example/s", <|"Method" -> "POST", "Query" -> {"q" -> "a b"}, "Body" -> "abc"|>);

>> r[{"URL", "Method", "ContentType"}]
<|URL->http://maths.example/s?q=a+b,Method->POST,ContentType->text/plain;charset=utf-8|>

>> HTTPRequest(<|"Scheme" -> "https", "Domain" -> "maths.example", "Path" -> {"", "x", "y"}|>)["URL"]
https://maths.example/x/y
```

### Related terms
[HTTPResponse](HTTPResponse.md), [URLRead](URLRead.md), `URLBuild`, `URLParse`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HTTPRequest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HTTPFunctions.java#L78)
