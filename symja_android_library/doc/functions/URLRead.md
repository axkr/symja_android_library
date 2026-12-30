## URLRead

```
URLRead("url")
URLRead(HTTPRequest(...))
```

> send the request and give the `HTTPResponse` the server answered with. Redirects are followed. A status like `404` is an answer too.

```
URLRead(request, "prop")
URLRead(request, {"prop1", "prop2", ...})
```

> a property of the response, or an association of several, like `"StatusCode"` or `"Body"`.

```
URLRead({request1, request2, ...})
```

> send the requests one after the other and give the list of responses.

A request which cannot be sent or answered prints `URLRead::invhttp` with the reason and gives `Failure("ConnectionFailure", <|"MessageTemplate" :> URLRead::iurl, "MessageParameters" -> {url}, "URL" -> url, "HTTPRequest" -> req, "Counter" -> 1|>)`; its `"Message"` is "Could not connect to url.". A URL which is not well formed gives the failure without a message. An argument which is neither a URL nor an `HTTPRequest` leaves `URLRead` unevaluated.

The answer is read into memory, so it may be at most 16 MB long. In a session which is confined to a directory or which has no file system access, only `GET` and `HEAD` requests to `http` and `https` addresses on the public internet are sent.

### Examples

```
>> URLRead("https://en.wikipedia.org/w/api.php?action=query&meta=siteinfo&format=json", {"StatusCode", "ContentType"})
<|StatusCode->200,ContentType->application/json; charset=utf-8|>
```

A `POST` request with a form body:

```
URLRead(HTTPRequest("https://server.example/form", <|"Method" -> "POST", "Body" -> {"x" -> "1"}|>), "StatusCode")
```

### Related terms
[HTTPRequest](HTTPRequest.md), [HTTPResponse](HTTPResponse.md), [URLExecute](URLExecute.md), `URLFetch`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of URLRead](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HTTPFunctions.java#L177)
