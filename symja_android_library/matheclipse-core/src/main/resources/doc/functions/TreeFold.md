## TreeFold

```
TreeFold(f, tree)
```

> gives the data of a leaf, and `f(data, {results of the children})` for an inner node.

```
TreeFold(f)
```

> is the operator form.

### Examples

```
>> TreeFold(h, Tree(r, {u, Tree(v, {w, z})}))
h(r,{u,h(v,{w,z})})

>> TreeFold(Plus @@ Prepend(#2, #1) &, Tree(1, {2, Tree(3, {4, 5})}))
15
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeFold](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L644)
