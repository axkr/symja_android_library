package org.matheclipse.core.io;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The image readers and writers used by <code>Import</code> and <code>Export</code>.
 *
 * <p>
 * <code>Export</code> lives in <code>matheclipse-core</code>, which must not depend on
 * <code>matheclipse-image</code>, so the dependency is inverted: <code>ImageInit.init()</code>
 * installs an implementation here and core calls it through this interface. The same pattern
 * <code>matheclipse-bio</code> uses for {@link BioSequenceFormat} and
 * <code>matheclipse-compile</code> for <code>IExprCompiler</code>.
 *
 * <p>
 * While no implementation is installed, <code>Import</code> and <code>Export</code> fall back to
 * the pixel matrix handling they had before, so core on its own keeps working. With one installed
 * they read and write an <code>Image</code> object instead, and gain every format
 * <code>javax.imageio</code> has a plugin for.
 */
public interface ImageFormatIO {

  /** Whether {@link #importImage(InputStream, Extension)} can read <code>format</code>. */
  boolean canImport(Extension format);

  /** Whether {@link #exportImage(OutputStream, IExpr, Extension)} can write <code>format</code>. */
  boolean canExport(Extension format);

  /**
   * Read an image.
   *
   * @return the image, or {@link org.matheclipse.core.expression.F#NIL} if the stream holds no
   *         image of that format
   */
  IExpr importImage(InputStream inputStream, Extension format);

  /**
   * Write <code>expr</code> - an image, a graphics object, or a matrix of pixel values.
   *
   * @return <code>false</code> if <code>expr</code> is not an image, or writing failed
   */
  boolean exportImage(OutputStream outputStream, IExpr expr, Extension format);

  /** Whether a reader for pictures of this <code>format</code> is installed. */
  static boolean isImportFormat(Extension format) {
    ImageFormatIO imageFormatIO = get();
    return imageFormatIO != null && imageFormatIO.canImport(format);
  }

  /**
   * Read the picture a file with these <code>bytes</code> holds.
   *
   * @return {@link F#NIL} if the reader isn't installed or the bytes are no picture
   */
  static @AllowNIL IExpr fromBytes(byte[] bytes, Extension format) {
    return isImportFormat(format) ? get().importImage(new ByteArrayInputStream(bytes), format)
        : F.NIL;
  }

  /**
   * The bytes of the picture file <code>Export</code> writes for <code>expr</code>.
   *
   * @return <code>null</code> if <code>format</code> is no picture format with an installed writer
   *         or <code>expr</code> is no picture
   */
  static byte[] toBytes(IExpr expr, Extension format) {
    ImageFormatIO imageFormatIO = get();
    if (imageFormatIO == null || !imageFormatIO.canExport(format)) {
      return null;
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    return imageFormatIO.exportImage(out, expr, format) ? out.toByteArray() : null;
  }

  /**
   * The picture format the first <code>bytes</code> of a file stand for.
   *
   * @return <code>null</code> if they aren't those of a PNG, GIF, JPEG or TIFF file
   */
  static Extension formatOf(byte[] bytes) {
    if (startsWith(bytes, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n')) {
      return Extension.PNG;
    }
    if (startsWith(bytes, 'G', 'I', 'F', '8', '7', 'a')
        || startsWith(bytes, 'G', 'I', 'F', '8', '9', 'a')) {
      return Extension.GIF;
    }
    if (startsWith(bytes, 0xFF, 0xD8, 0xFF)) {
      return Extension.JPEG;
    }
    if (startsWith(bytes, 'I', 'I', 42, 0) || startsWith(bytes, 'M', 'M', 0, 42)) {
      return Extension.TIFF;
    }
    return null;
  }

  private static boolean startsWith(byte[] bytes, int... signature) {
    if (bytes.length < signature.length) {
      return false;
    }
    for (int i = 0; i < signature.length; i++) {
      if ((bytes[i] & 0xFF) != signature[i]) {
        return false;
      }
    }
    return true;
  }

  /** Install the reader/writer. Called from <code>org.matheclipse.image.ImageInit</code>. */
  static void install(ImageFormatIO imageFormatIO) {
    ImageFormatIOHolder.instance = imageFormatIO;
  }

  /** @return the installed reader/writer, or <code>null</code> */
  static ImageFormatIO get() {
    return ImageFormatIOHolder.instance;
  }
}

/**
 * The installed reader/writer, or <code>null</code> when <code>matheclipse-image</code> is not
 * present.
 */
final class ImageFormatIOHolder {
  static ImageFormatIO instance;

  private ImageFormatIOHolder() {}
}
