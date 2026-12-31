## TreeLeafQ

```
TreeLeafQ(expr)
```

> gives `True` if `expr` is a leaf `Tree(data, None)`.

### Examples

```
>> TreeLeafQ(Tree(u, None))
True

>> TreeLeafQ(Tree(u, {}))
False
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeLeafQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L275)
