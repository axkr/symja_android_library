## RunThrough

```
RunThrough("command", expr)
```

> runs the external program `command` with the input form of `expr` as its standard input and reads its standard output as an expression. An empty output gives `Null`. Only available when access to the operating system is enabled (`Config.OS_ACCESS_ENABLED`); otherwise the message `RunThrough::sandbox` is printed and the result is `$Failed`.

### Examples

```
>> RunThrough("cat", 1 + 2*u)
1+2*u
```

### Related terms 
`Run`, `RunProcess`, [ToExpression](ToExpression.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RunThrough](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessFunctions.java#L429)
