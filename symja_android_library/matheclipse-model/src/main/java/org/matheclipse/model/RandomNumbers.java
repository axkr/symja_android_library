package org.matheclipse.model;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The random number generators of the package <code>Modelica.Math.Random</code>, which are the
 * xorshift generators of S. Vigna. The state of a generator is a list of integers with 32 bits, so
 * the same seeds give the same numbers in each simulation.
 *
 * <p>
 * A state which changes in the events of a simulation isn't known when the equations are made. Each
 * element of the next state is then an expression <code>random(kind, k, state...)</code>, which gets
 * a value as soon as the state is known.
 */
final class RandomNumbers {

  private static final String PACKAGE = "Modelica.Math.Random.";
  private static final String GENERATORS = PACKAGE + "Generators.";
  private static final String UTILITIES = PACKAGE + "Utilities.";

  private static final String HASH = "Modelica.Utilities.Strings.hashString";

  /** The seed which <code>initializeImpureRandom</code> returns, too. */
  private static final int IMPURE_SEED = 715827883;

  /** The names of the generators with the numbers of the integers in their states. */
  private static final Map<String, Integer> SIZES =
      Map.of("Xorshift64star", 2, "Xorshift128plus", 4, "Xorshift1024star", 33);

  /** The names of the functions with the names of their arguments. */
  static final Map<String, List<String>> ARGUMENTS = arguments();

  private static final List<String> SEEDS = List.of("localSeed", "globalSeed");

  private static Map<String, List<String>> arguments() {
    Map<String, List<String>> arguments = new HashMap<>();
    SIZES.keySet().forEach(generator -> {
      arguments.put(GENERATORS + generator + ".random", List.of("stateIn"));
      arguments.put(GENERATORS + generator + ".initialState", List.of("localSeed", "globalSeed"));
    });
    arguments.put(UTILITIES + "initialStateWithXorshift64star",
        List.of("localSeed", "globalSeed", "nState"));
    arguments.put(UTILITIES + "automaticGlobalSeed", List.of());
    arguments.put(UTILITIES + "initializeImpureRandom", List.of("seed"));
    arguments.put(HASH, List.of("string"));
    return Map.copyOf(arguments);
  }

  /**
   * <code>random(size, k, i1, i2, ...)</code> is the element <code>k</code> of what a generator with
   * this size of its state gives, where the random number itself is the element 0. The initial
   * states for two seeds have the size with a minus sign.
   */
  private static final ISymbol RANDOM =
      F.localFunction("random", new AbstractCoreFunctionEvaluator() {
        @Override
        public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
          int[] values = new int[ast.argSize()];
          for (int i = 0; i < values.length; i++) {
            IExpr value = engine.evaluate(ast.get(i + 1));
            double number = value.isRealResult() ? value.evalfNaN() : Double.NaN;
            if (Double.isNaN(number)) {
              return F.NIL;
            }
            values[i] = (int) Math.round(number);
          }
          int size = values[0];
          int[] state = Arrays.copyOfRange(values, 2, values.length);
          if (size < 0) {
            return F.ZZ(initialState(state[0], state[1], -size)[values[1] - 1]);
          }
          double number = next(state);
          return values[1] == 0 ? F.num(number) : F.ZZ(state[values[1] - 1]);
        }
      });

  private RandomNumbers() {}

  /**
   * The results of a function.
   *
   * @param values the values of the arguments
   * @param known gives the value of an expression with parameters
   */
  static List<IExpr> call(String name, Map<String, IExpr> values,
      UnaryOperator<IExpr> known, EvalEngine engine) {
    String function = name.substring(name.lastIndexOf('.') + 1);
    switch (function) {
      case "automaticGlobalSeed":
        return List.of(F.ZZ(engine.getRandom().nextInt(1, Integer.MAX_VALUE)));
      case "initializeImpureRandom":
        return List.of(F.ZZ(IMPURE_SEED));
      case "hashString":
        return List.of(F.ZZ(
            hash(known.apply(ExternalFunctions.argument(values, "string", name)).toString())));
      case "random": {
        int size = SIZES.get(generator(name));
        IExpr state = ExternalFunctions.argument(values, "stateIn", name);
        if (!state.isList() || state.argSize() != size) {
          throw FlatModel.unsupported("not a state of the generator " + name + ": " + state);
        }
        List<IExpr> integers = new ArrayList<>();
        ((IAST) state).forEach(x -> integers.add(x));
        return List.of(engine.evaluate(random(size, 0, integers)),
            F.mapRange(1, size + 1, k -> engine.evaluate(random(size, k, integers))));
      }
      default: {
        int size = function.equals("initialState") ? SIZES.get(generator(name))
            : known.apply(ExternalFunctions.argument(values, "nState", name)).toIntDefault();
        if (size < 1 || size > ModelicaArrays.MAX_ELEMENTS) {
          throw FlatModel.unsupported("not the size of a state: " + values.get("nState"));
        }
        List<IExpr> seeds =
            SEEDS.stream().map(seed -> ExternalFunctions.argument(values, seed, name)).toList();
        return List
            .of(F.mapRange(1, size + 1, k -> engine.evaluate(random(-size, k, seeds))));
      }
    }
  }

  /** The name of the generator in the name of one of its functions. */
  private static String generator(String name) {
    return name.substring(GENERATORS.length(), name.lastIndexOf('.'));
  }

  private static IExpr random(int size, int element, List<IExpr> state) {
    IASTAppendable random = F.ast(RANDOM, state.size() + 2);
    random.append(F.ZZ(size));
    random.append(F.ZZ(element));
    state.forEach(random::append);
    return random;
  }

  // ------------------------------------------------------------------------------ generators

  private static long join(int low, int high) {
    return (low & 0xFFFFFFFFL) | (long) high << 32;
  }

  private static void split(long value, int[] state, int index) {
    state[index] = (int) value;
    state[index + 1] = (int) (value >>> 32);
  }

  /** A number between 0 and 1 for an integer with 64 bits. */
  private static double uniform(long value) {
    return value * 0x1.0p-64 + 0.5;
  }

  /** Change the state of a generator, whose size tells which one it is, and give a number. */
  static double next(int[] state) {
    switch (state.length) {
      case 2: {
        long x = join(state[0], state[1]);
        x ^= x >>> 12;
        x ^= x << 25;
        x ^= x >>> 27;
        x *= 2685821657736338717L;
        split(x, state, 0);
        return uniform(x);
      }
      case 4: {
        long s1 = join(state[0], state[1]);
        long s0 = join(state[2], state[3]);
        s1 ^= s1 << 23;
        long x = (s1 ^ s0 ^ s1 >>> 17 ^ s0 >>> 26) + s0;
        split(s0, state, 0);
        split(x, state, 2);
        return uniform(x);
      }
      case 33: {
        int p = state[32] & 15;
        long s0 = join(state[2 * p], state[2 * p + 1]);
        p = p + 1 & 15;
        long s1 = join(state[2 * p], state[2 * p + 1]);
        s1 ^= s1 << 31;
        s1 ^= s1 >>> 11;
        s0 ^= s0 >>> 30;
        long x = s0 ^ s1;
        split(x, state, 2 * p);
        state[32] = p;
        return uniform(x * 1181783497276652981L);
      }
      default:
        throw new IllegalArgumentException("size of the state: " + state.length);
    }
  }

  /** The numbers of steps after which a bad seed gives good random numbers. */
  private static final int WARM_UP = 10;

  /** The initial state of a generator, which another one makes of two seeds. */
  static int[] initialState(int localSeed, int globalSeed, int size) {
    int[] pair = {localSeed == 0 && globalSeed == 0 ? 126247697 : localSeed, globalSeed};
    for (int i = 0; i < WARM_UP; i++) {
      next(pair);
    }
    int[] state = new int[size];
    for (int i = 0; i < size; i += 2) {
      if (i > 0) {
        next(pair);
      }
      state[i] = pair[0];
      if (i + 1 < size) {
        state[i + 1] = pair[1];
      }
    }
    return state;
  }

  /** The hash function of A. Partow for the bytes of a string. */
  static int hash(String string) {
    int hash = 0xAAAAAAAA;
    byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
    for (int i = 0; i < bytes.length; i++) {
      int c = bytes[i] & 0xFF;
      hash ^= (i & 1) == 0 ? hash << 7 ^ c * (hash >>> 3) : ~((hash << 11) + (c ^ hash >>> 5));
    }
    return hash;
  }
}
