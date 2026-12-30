## Tree

```
Tree(data, {child1, child2, ...})
```

> is a tree with the given data and children. A child which is not a tree becomes the leaf `Tree(child, None)`.

```
Tree(data, None)
```

> is a leaf.

### Examples

```
>> Tree(r, {u, Tree(v, {w})})
Tree(r,{Tree(u,None),Tree(v,{Tree(w,None)})})
```

### Related terms 
[TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Tree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L234)
