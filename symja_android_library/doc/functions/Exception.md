## Exception

```
Exception("tag")
Exception({"tag1", tag2, ...})
Exception(tags, payload)
Exception(tags, assoc)
```

> an exception object with the tags, strings or symbols, and an optional payload. It is `Exception({tags...}, <|"ExceptionPayload" -> payload, "ExceptionValidated" -> True, "ExceptionAPIVersion" -> "1"|>)`. An association as second argument is the data of the exception and gets the keys `"ExceptionValidated"` and `"ExceptionAPIVersion"`. An exception object stays as it is, also as the only argument of `Exception`.

```
Exception(...)["key"]
Exception(...)[{"key1", "key2", ...}]
```

> a value of its association, `Missing("NotAvailable", "key")` for a key it doesn't have. These properties are derived from the object:

- `"Tag"` and `"ExceptionTagList"`: the list of tags; `"ExceptionTag"`: the first tag.
- `"ExceptionFailureTag"`: the `"ExceptionFailureTag"` key of the data, else the first tag.
- `"ExceptionData"`: the data without `"ExceptionValidated"`, with the keys `"ExceptionTag"`, `"ExceptionTagList"` and `"ExceptionFailureTag"`.
- `"ExceptionFailure"`: the data as `Failure(failureTag, <|...|>)`.
- `"Message"`: the text of its `"MessageTemplate"` with the `"MessageParameters"`, or `"An unknown exception occurred."`.
- `"Properties"`: the 6 names `"Message"`, `"ExceptionTag"`, `"ExceptionTagList"`, `"ExceptionData"`, `"ExceptionAPIVersion"`, `"ExceptionFailure"`, followed by the other keys of `"ExceptionData"`.

A single argument which is not a tag, or an empty list of tags, prints `Exception::untagged` and gives an exception with the tag `"ErrorHandlingException"` which describes the refusal; with a second argument the call stays unevaluated. Given data keeps its keys except `"ExceptionValidated"`, `"ExceptionAPIVersion"`, `"ExceptionTag"` and `"ExceptionTagList"`, which the system sets; the last three print `Exception::rsrvd`. A given `"ExceptionFailureTag"` is kept. `Confirm` treats an exception as a failure.

### Examples

```
>> e = Exception({"io", port}, {7, 8})
Exception({io,port},<|ExceptionPayload->{7,8},ExceptionValidated->True,ExceptionAPIVersion->1|>)

>> e["ExceptionPayload"]
{7,8}

>> e["Tag"]
{io,port}

>> e["ExceptionFailure"]
Failure(io,<|ExceptionPayload->{7,8},ExceptionAPIVersion->1,ExceptionTagList->{io,port}|>)

>> Exception("io", <|"code" -> 12|>)
Exception({io},<|code->12,ExceptionValidated->True,ExceptionAPIVersion->1|>)
```

### Related terms
[ExceptionQ](ExceptionQ.md), [ExceptionTypes](ExceptionTypes.md), [ExceptionTypeRegisteredQ](ExceptionTypeRegisteredQ.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Exception](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L107)
