package org.matheclipse.core.system;

/**
 * Names for {@code @ResourceLock}: switches of the JVM which only a few test classes use. These
 * classes don't run at the same time, all others do.
 *
 * <p>
 * The test classes run concurrently in one JVM. A test which changes a switch that other tests read
 * without knowing of it, such as a size limit or a setting of the parser, is in a class with
 * {@code @Isolated} instead. Such a class should be small, because nothing else runs besides it.
 */
public final class TestResources {

  /** {@link org.matheclipse.core.basic.Config#OS_ACCESS_ENABLED} and the relaunch command. */
  public static final String OS_ACCESS = "OS_ACCESS_ENABLED";

  private TestResources() {}
}
