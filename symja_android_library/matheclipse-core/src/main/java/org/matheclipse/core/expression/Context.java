package org.matheclipse.core.expression;

import java.io.IOException;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.trie.TrieMatch;

public class Context implements Serializable {

  private static final long serialVersionUID = 8656114325955206899L;

  /** The map for predefined (context &quot;System&quot;) symbols */
  public static final Map<String, ISymbol> PREDEFINED_SYMBOLS_MAP =
      Config.TRIE_STRING2SYMBOL_BUILDER.withMatch(TrieMatch.EXACT).build();

  public static final String DUMMY_CONTEXT_NAME = "DUMMY`";

  public static final Context DUMMY = new Context(DUMMY_CONTEXT_NAME, null);

  /**
   * The context of the formal symbols before they became {@link FormalSymbol}s in
   * <code>System`</code>. No symbol lives here any more; the name is only recognized when an old
   * serialized expression is read back.
   */
  public static final String FORMAL_CONTEXT_NAME = "FORMAL`";

  /** See {@link #FORMAL_CONTEXT_NAME}. */
  public static final Context FORMAL = new Context(FORMAL_CONTEXT_NAME, null);

  // Global context should not be defined global, but per EvalEngine
  // public final static Context GLOBAL = new Context("Global`");
  public static final String SYSTEM_CONTEXT_NAME = "System`";

  public static final Context SYSTEM =
      new Context(SYSTEM_CONTEXT_NAME, null, PREDEFINED_SYMBOLS_MAP);

  // public final static Context INTEGRATE = new Context("Integrate`");

  public static final String RUBI_STR = "Rubi`";

  public static Context RUBI = new Context(RUBI_STR);

  private String contextName;

  private transient Context parentContext;

  private Map<String, ISymbol> symbolTable;

  // Module locals must be found by the parser while expressions still reference them, but
  // the context must not keep every discarded local alive for the rest of the session.
  private transient Map<String, ISymbol> temporarySymbols;

  public synchronized void putTemporary(ISymbol symbol) {
    if (temporarySymbols == null) {
      temporarySymbols = new com.google.common.collect.MapMaker().weakValues().makeMap();
    }
    temporarySymbols.put(symbol.getSymbolName(), symbol);
  }

  /** Forget the temporary symbols, so that JUnit tests can number Module locals from 1 again. */
  public synchronized void clearTemporary4JUnit() {
    temporarySymbols = null;
  }

  public synchronized void retainTemporary(ISymbol symbol) {
    if (temporarySymbols != null
        && temporarySymbols.remove(symbol.getSymbolName(), symbol)) {
      symbolTable.put(symbol.getSymbolName(), symbol);
    }
  }

  private transient Class<?> javaClass = null;

  /** See {@link #getEpochs()}. */
  private transient EvalEngine.DefinitionEpochs epochs = null;

  /** Create the <code>Global`</code> context of one engine and of the copies which work for it. */
  static Context engineContext() {
    Context context = new Context(GLOBAL_CONTEXT_NAME);
    context.epochs = new EvalEngine.DefinitionEpochs();
    return context;
  }

  /**
   * Where the changes of the symbols of this context are noted if only one engine and its copies
   * see them; <code>null</code> for a context which all engines share.
   */
  public EvalEngine.DefinitionEpochs getEpochs() {
    return epochs;
  }

  public static final String GLOBAL_CONTEXT_NAME = "Global`";

  /** constructor for serialization */
  private Context() {}

  public Context(String contextName) {
    this(contextName, null, new HashMap<>());
  }

  public Context(String contextName, Context parentContext) {
    this(contextName, parentContext, new HashMap<>());
  }

  private Context(String contextName, Context parentContext, Map<String, ISymbol> symbolTable) {
    this.symbolTable = symbolTable;
    this.contextName = contextName;
    this.parentContext = parentContext;
  }

  public Context copy() {
    if (this == SYSTEM) {
      return SYSTEM;
    }
    Context result = new Context(contextName, parentContext, new HashMap<>(symbolTable));
    result.epochs = epochs;
    if (temporarySymbols != null) {
      for (ISymbol symbol : temporarySymbols.values()) {
        result.putTemporary(symbol);
      }
    }
    return result;
  }

  /**
   * The symbols of this context without the weakly held temporary symbols, for listings. Which
   * temporary symbols are still there depends on the garbage collector.
   */
  public Set<Entry<String, ISymbol>> entrySet() {
    return symbolTable.entrySet();
  }

  /**
   * The symbols of this context including the temporary symbols which aren't collected yet, for
   * saving the context or looking up a symbol by its exact name.
   */
  public Set<Entry<String, ISymbol>> entrySetWithTemporaries() {
    if (temporarySymbols == null || temporarySymbols.isEmpty()) {
      return symbolTable.entrySet();
    }
    Map<String, ISymbol> snapshot = new HashMap<>(temporarySymbols);
    snapshot.putAll(symbolTable);
    return snapshot.entrySet();
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof Context) {
      return contextName.equals(((Context) obj).contextName);
    }
    return false;
  }

  public ISymbol get(String key) {
    ISymbol symbol = symbolTable.get(key);
    return symbol != null || temporarySymbols == null ? symbol : temporarySymbols.get(key);
  }

  /**
   * Get the &quot;pure&quot; context name without prepending the parent context name.
   *
   * @return
   */
  public String getContextName() {
    return contextName;
  }

  /**
   * Get the java class if this is a <code>JavaFunctions</code> class context. <code>null</code>
   * otherwise.
   *
   * @return <code>null</code> if this is not a context for Java classes
   */
  public Class<?> getJavaClass() {
    return javaClass;
  }

  /**
   * If the current parent context isn't <code>null</code> or <code>Global`</code> get the complete
   * context name prepended with the parent context name.
   *
   * @return
   */
  public String completeContextName() {
    String completeContextName = contextName;
    if (parentContext != null) {
      String packageName = parentContext.getContextName();
      if (!packageName.equals(Context.GLOBAL_CONTEXT_NAME)) {
        completeContextName = packageName.substring(0, packageName.length() - 1) + contextName;
      }
    }
    return completeContextName;
  }

  @Override
  public int hashCode() {
    return 47 + contextName.hashCode();
  }

  public boolean isGlobal() {
    return contextName.equals(Context.GLOBAL_CONTEXT_NAME);
  }

  public boolean isSystem() {
    return contextName.equals(Context.SYSTEM_CONTEXT_NAME);
  }

  /**
   * Take <code>symbol</code> out of this context, so that the next reference to its name creates a
   * new symbol, which is what <code>Remove</code> does.
   *
   * @return <code>true</code> if the symbol was found
   */
  public boolean remove(ISymbol symbol) {
    if (this == SYSTEM) {
      SYSTEM_CHANGES.incrementAndGet();
    }
    boolean removed = symbolTable.values().remove(symbol);
    return (temporarySymbols != null
        && temporarySymbols.remove(symbol.getSymbolName(), symbol)) || removed;
  }

  public ISymbol put(String key, ISymbol value) {
    if (this == SYSTEM) {
      SYSTEM_CHANGES.incrementAndGet();
    }
    ISymbol temporary = temporarySymbols == null ? null : temporarySymbols.remove(key);
    ISymbol previous = symbolTable.put(key, value);
    return previous != null ? previous : temporary;
  }

  /** Counts how often a name of the {@link #SYSTEM} context was removed or set again. */
  private static final java.util.concurrent.atomic.AtomicInteger SYSTEM_CHANGES =
      new java.util.concurrent.atomic.AtomicInteger();

  /**
   * A number which changes whenever a name of the {@link #SYSTEM} context may stand for another
   * symbol than before. A new name leaves it unchanged. Whoever remembers the symbol of a system
   * name has to remember this number with it.
   */
  public static int systemChanges() {
    return SYSTEM_CHANGES.get();
  }

  public synchronized ISymbol computeIfAbsent(String key,
      Function<String, ISymbol> mappingFunction) {
    ISymbol existing = get(key);
    return existing != null ? existing : symbolTable.computeIfAbsent(key, mappingFunction);
  }

  private void readObject(java.io.ObjectInputStream stream)
      throws IOException, ClassNotFoundException {
    contextName = stream.readUTF();
    int size = stream.readInt();
    symbolTable = new ConcurrentHashMap<>(size + size / 10);
    // the symbols read below look their context up by name in the engine's context path; a
    // context of another name must not take the place of Global`, and one which isn't in the path
    // is registered by its name
    EvalEngine.get().replaceContext(this);
    String[] table = new String[size];
    for (int i = 0; i < size; i++) {
      table[i] = stream.readUTF();
    }
    for (String key : table) {
      ISymbol symbol = (ISymbol) stream.readObject();
      if ((symbol.getAttributes() & ISymbol.TEMPORARY) != 0) {
        putTemporary(symbol);
      } else {
        symbolTable.put(key, symbol);
      }
    }
  }

  public ISymbol remove(String key) {
    if (this == SYSTEM) {
      SYSTEM_CHANGES.incrementAndGet();
    }
    ISymbol temporary = temporarySymbols == null ? null : temporarySymbols.remove(key);
    ISymbol previous = symbolTable.remove(key);
    return previous != null ? previous : temporary;
  }

  /**
   * If this is a <code>JavaFunctions</code> class context the class to this context.
   *
   * @param javaClass
   */
  public void setJavaClass(Class<?> javaClass) {
    this.javaClass = javaClass;
  }

  public int size() {
    return symbolTable.size() + (temporarySymbols == null ? 0 : temporarySymbols.size());
  }

  @Override
  public String toString() {
    return contextName;
  }

  private Object readResolve() {
    if (contextName.equals(DUMMY_CONTEXT_NAME)) {
      return DUMMY;
    } else if (contextName.equals(SYSTEM_CONTEXT_NAME)) {
      return SYSTEM;
    }
    return this;
  }

  private void writeObject(java.io.ObjectOutputStream stream) throws java.io.IOException {
    stream.writeUTF(contextName);
    Map<String, ISymbol> snapshot = new HashMap<>();
    for (Entry<String, ISymbol> entry : entrySetWithTemporaries()) {
      snapshot.put(entry.getKey(), entry.getValue());
    }
    stream.writeInt(snapshot.size());
    for (String key : snapshot.keySet()) {
      stream.writeUTF(key);
    }
    for (ISymbol symbol : snapshot.values()) {
      stream.writeObject(symbol);
    }
  }
}
