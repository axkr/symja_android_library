## TreeRules

```
TreeRules(tree)
```

> gives the nested rules of `tree`: a leaf is its data, an inner node `data -> {rules of the children}`.

### Examples

```
>> TreeRules(Tree(1, {2, Tree(3, {4})}))
1->{2,3->{4}}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)
