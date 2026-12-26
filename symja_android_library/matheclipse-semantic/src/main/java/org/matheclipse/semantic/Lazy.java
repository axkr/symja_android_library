package org.matheclipse.semantic;

import java.util.function.Supplier;

/**
 * A value which is made when it is needed first.
 *
 * <p>
 * It is made in a thread of its own: the time limit of the evaluation which needs it doesn't stop
 * the work half way. A static initializer which is stopped would leave its class unusable until the
 * end of the process. If the work fails, it is done again the next time.
 */
final class Lazy<T> {
  private final Supplier<T> work;

  private volatile T value;

  Lazy(Supplier<T> work) {
    this.work = work;
  }

  T get() {
    T result = value;
    if (result == null) {
      synchronized (this) {
        result = value;
        if (result == null) {
          result = make();
          value = result;
        }
      }
    }
    return result;
  }

  private T make() {
    Work<T> made = new Work<>(work);
    Thread thread = new Thread(made, "matheclipse-semantic-lazy");
    thread.setDaemon(true);
    thread.start();
    boolean isInterrupted = false;
    while (true) {
      try {
        thread.join();
        break;
      } catch (InterruptedException ex) {
        // the time is over: the evaluation stops as soon as the value is there
        isInterrupted = true;
      }
    }
    if (isInterrupted) {
      Thread.currentThread().interrupt();
    }
    if (made.failure != null) {
      throw new IllegalStateException(made.failure);
    }
    return made.result;
  }

  private static final class Work<T> implements Runnable {
    private final Supplier<T> work;

    private T result;

    private Throwable failure;

    Work(Supplier<T> work) {
      this.work = work;
    }

    @Override
    public void run() {
      try {
        result = work.get();
      } catch (RuntimeException | Error ex) {
        failure = ex;
      }
    }
  }
}
