## Names

```
Names(string) 
```

or

```
Names(pattern) 
```

> return the symbols from the context path matching the `string` or `pattern`.

In a string, `*` stands for any characters and `@` for one or more characters which aren't upper case letters. In the part for the symbol name neither of them matches a context mark, so ``"ctx`*"`` doesn't list the symbols of ``ctx`sub` ``, which ``"ctx`*`*"`` does.

The name of a symbol whose context is on `$ContextPath` or is `$Context` is given without its context.
 
### Examples

```
>> nmdoc`view = 1; nmdoc`private`hidden = 2;

>> Names("nmdoc`*")
{nmdoc`view}

>> Block({$ContextPath = Prepend($ContextPath, "nmdoc`")}, Names("nmdoc`*"))
{view}
```

```
>> sysnames = Names("System`*"); 
			 
>> Select(sysnames, MemberQ(Attributes(#), OneIdentity) &) // InputForm 
{"And","BitAnd","BitOr","BitXor","Composition","Dot","GCD","Intersection","Join","Max","Min","NonCommutativeMultiply","Or","Plus","Power","RightComposition","StringExpression","StringJoin","TensorProduct","Times","Union","Xor"}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Names](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IOFunctions.java#L481)
